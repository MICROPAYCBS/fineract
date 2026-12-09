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
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.springframework.stereotype.Component;

/**
 * Calls the fraud engine about one customer: whether alerts are open (they block an erasure) and, once the customer is
 * erased, the scrub of the customer's name and notes there. Off when fineract.module.privacy.fraud-engine-url is empty.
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

    private final PrivacySettings settings;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    public boolean isConfigured() {
        return !settings.getFraudEngineUrl().isEmpty();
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

    private JsonObject call(String method, Long clientId, String what) throws EngineUnavailableException {
        final String tenant = ThreadLocalContextUtil.getTenant() == null ? "default"
                : ThreadLocalContextUtil.getTenant().getTenantIdentifier();
        final URI uri = URI.create(settings.getFraudEngineUrl() + "/api/v1/privacy/clients/" + clientId + "/" + what + "?tenantId="
                + URLEncoder.encode(tenant, StandardCharsets.UTF_8));
        final HttpRequest request = HttpRequest.newBuilder(uri).timeout(TIMEOUT).header("X-API-Key", settings.getFraudEngineApiKey())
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
