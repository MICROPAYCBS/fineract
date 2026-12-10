/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.service;

import static org.apache.fineract.fraud.hold.service.FraudHoldConstants.MODULE_ENABLED_PROPERTY;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection;
import org.apache.fineract.fraud.engine.exception.FraudEngineException;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Calls the fraud engine's API for the current tenant with the stored connection, adding the X-API-Key header. 10 s
 * connect and request timeouts; after a connect failure or timeout, calls for the same tenant and base URL fail fast
 * for 30 s. Logs the method, the engine path (never the query) and the outcome only: never the key, the address or a
 * body.
 */
@Slf4j
@Component
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class FraudEngineHttpClient {

    static final Duration TIMEOUT = Duration.ofSeconds(10);
    static final long CIRCUIT_OPEN_NANOS = TimeUnit.SECONDS.toNanos(30);

    /** The engine's answer, any status. */
    public record EngineResponse(int status, String body) {

        public boolean isSuccess() {
            return status / 100 == 2;
        }

        @Override
        public String toString() {
            return "EngineResponse[status=" + status + "]";
        }
    }

    private final FraudEngineConnectionService connections;
    private final HttpClient httpClient;
    private final LongSupplier nanoTime;
    private final Map<String, Long> openUntil = new ConcurrentHashMap<>();

    @Autowired
    public FraudEngineHttpClient(FraudEngineConnectionService connections) {
        this(connections, HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build(),
                System::nanoTime);
    }

    FraudEngineHttpClient(FraudEngineConnectionService connections, HttpClient httpClient, LongSupplier nanoTime) {
        this.connections = connections;
        this.httpClient = httpClient;
        this.nanoTime = nanoTime;
    }

    /**
     * Sends the request and returns the engine's answer whatever its status.
     *
     * @param path
     *            the engine path, starting with /api/v1/
     * @param query
     *            the encoded query string without '?', or null
     * @param jsonBody
     *            the request body, or null for none
     * @throws FraudEngineException
     *             unconfigured, or unreachable (connect failure, timeout, circuit open)
     */
    // The causes are dropped on purpose: their messages can carry the engine's address, which must not reach a log or
    // a response.
    @SuppressWarnings("checkstyle:AvoidHidingCauseException")
    public EngineResponse exchange(String method, String path, String query, String jsonBody) {
        final FraudEngineConnection connection = connections.current();
        if (!connection.configured()) {
            log.debug("Fraud engine {} {}: not configured", method, path);
            throw FraudEngineException.unconfigured();
        }
        final String circuit = tenantIdentifier() + "|" + connection.baseUrl();
        final Long until = openUntil.get(circuit);
        if (until != null) {
            if (nanoTime.getAsLong() - until < 0) {
                log.debug("Fraud engine {} {}: skipped, engine unreachable recently", method, path);
                throw FraudEngineException.unreachable();
            }
            openUntil.remove(circuit, until);
        }
        final HttpRequest request;
        try {
            final HttpRequest.Builder builder = HttpRequest
                    .newBuilder(URI.create(connection.baseUrl() + path + (query == null || query.isEmpty() ? "" : "?" + query)))
                    .timeout(TIMEOUT).header("X-API-Key", connection.apiKey()).header("Accept", "application/json");
            if (jsonBody == null) {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                builder.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(jsonBody));
            }
            request = builder.build();
        } catch (IllegalArgumentException e) {
            log.warn("Fraud engine {} {}: request could not be built", method, path);
            throw FraudEngineException.unconfigured();
        }
        try {
            final HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            log.debug("Fraud engine {} {}: {}", method, path, response.statusCode());
            return new EngineResponse(response.statusCode(), response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Fraud engine {} {}: interrupted", method, path);
            throw FraudEngineException.unreachable();
        } catch (IOException e) {
            openUntil.put(circuit, nanoTime.getAsLong() + CIRCUIT_OPEN_NANOS);
            log.warn("Fraud engine {} {}: unreachable ({})", method, path, e.getClass().getSimpleName());
            throw FraudEngineException.unreachable();
        }
    }

    /** As {@link #exchange}, but a non-2xx answer or a body that is not JSON becomes a {@link FraudEngineException}. */
    public String send(String method, String path, String query, String jsonBody) {
        final EngineResponse response = exchange(method, path, query, jsonBody);
        if (!response.isSuccess()) {
            log.warn("Fraud engine {} {}: answered {}", method, path, response.status());
            throw errorFor(response.status());
        }
        parseJson(response.body());
        return response.body();
    }

    /** The error for a non-2xx status of the engine. */
    public static FraudEngineException errorFor(int status) {
        return switch (status) {
            case 401, 403 -> FraudEngineException.rejected();
            case 404 -> FraudEngineException.notFound();
            case 400 -> FraudEngineException.badRequest();
            default -> FraudEngineException.failed();
        };
    }

    /** The body as a JSON object or array; anything else is a failed call. */
    public static JsonElement parseJson(String body) {
        if (body == null || body.isBlank()) {
            throw FraudEngineException.failed();
        }
        try {
            final JsonElement element = JsonParser.parseString(body);
            if (element.isJsonObject() || element.isJsonArray()) {
                return element;
            }
        } catch (JsonParseException e) {
            // falls through
        }
        throw FraudEngineException.failed();
    }

    private static String tenantIdentifier() {
        final FineractPlatformTenant tenant = ThreadLocalContextUtil.getTenant();
        return tenant == null ? "" : tenant.getTenantIdentifier();
    }
}
