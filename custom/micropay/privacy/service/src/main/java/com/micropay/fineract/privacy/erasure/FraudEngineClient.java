/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.erasure;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micropay.fineract.privacy.service.PrivacySettings;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection;
import org.apache.fineract.fraud.engine.service.FraudEngineConnectionService;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Calls the fraud engine about one customer: whether alerts are open (they block an erasure) and, once the customer is
 * erased, the scrub of the customer's name and notes there. Uses the fraud module's engine connection for the tenant:
 * the stored setting, then fineract.module.fraud.engine-url / -api-key, then this module's legacy
 * fineract.module.privacy.fraud-engine-url / -api-key. Off when that connection has no valid address or no key. With
 * the fraud module switched off, only the legacy properties apply.
 */
@Component
@RequiredArgsConstructor
public class FraudEngineClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    /** The engine could not be asked or answered with an error. */
    public static class EngineUnavailableException extends Exception {

        private static final long serialVersionUID = 1L;

        public EngineUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public record OpenAlerts(long openAlerts, long openWatchlistAlerts) {
    }

    /** Where to call and with which key; never logged. */
    private record Endpoint(String baseUrl, String apiKey, boolean configured) {

        @Override
        public String toString() {
            return "Endpoint[configured=" + configured + "]";
        }
    }

    private final PrivacySettings settings;
    private final ObjectProvider<FraudEngineConnectionService> connections;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    public boolean isConfigured() {
        return endpoint().configured();
    }

    public OpenAlerts openAlerts(Long clientId) throws EngineUnavailableException {
        final JsonObject body = call("GET", clientId, "alerts");
        return new OpenAlerts(body.has("openAlerts") ? body.get("openAlerts").getAsLong() : 0L,
                body.has("openWatchlistAlerts") ? body.get("openWatchlistAlerts").getAsLong() : 0L);
    }

    /** Replaces the customer's name and clears the notes in the engine. Safe to repeat. */
    public void scrub(Long clientId) throws EngineUnavailableException {
        call("POST", clientId, "scrub");
    }

    private Endpoint endpoint() {
        final FraudEngineConnectionService shared = connections.getIfAvailable();
        if (shared != null) {
            final FraudEngineConnection connection = shared.current();
            return new Endpoint(connection.baseUrl(), connection.apiKey(), connection.configured());
        }
        final String url = settings.getFraudEngineUrl();
        final String key = settings.getFraudEngineApiKey();
        return new Endpoint(url, key, !url.isEmpty() && !key.isEmpty());
    }

    // An invalid address's exception carries the address itself, so it is not kept as the cause.
    @SuppressWarnings("checkstyle:AvoidHidingCauseException")
    private JsonObject call(String method, Long clientId, String what) throws EngineUnavailableException {
        final Endpoint endpoint = endpoint();
        if (!endpoint.configured()) {
            throw new EngineUnavailableException("The fraud engine connection is not set up.", null);
        }
        final String tenant = ThreadLocalContextUtil.getTenant() == null ? "default"
                : ThreadLocalContextUtil.getTenant().getTenantIdentifier();
        final URI uri;
        try {
            uri = URI.create(endpoint.baseUrl() + "/api/v1/privacy/clients/" + clientId + "/" + what + "?tenantId="
                    + URLEncoder.encode(tenant, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw new EngineUnavailableException("The fraud engine address is not valid.", null);
        }
        final HttpRequest request = HttpRequest.newBuilder(uri).timeout(TIMEOUT).header("X-API-Key", endpoint.apiKey())
                .header("Accept", "application/json").method(method, HttpRequest.BodyPublishers.noBody()).build();
        try {
            final HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new EngineUnavailableException("The fraud engine answered " + response.statusCode() + ".", null);
            }
            return JsonParser.parseString(response.body()).getAsJsonObject();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new EngineUnavailableException("Interrupted while asking the fraud engine.", e);
        } catch (IOException | RuntimeException e) {
            throw new EngineUnavailableException("The fraud engine could not be reached.", e);
        }
    }
}
