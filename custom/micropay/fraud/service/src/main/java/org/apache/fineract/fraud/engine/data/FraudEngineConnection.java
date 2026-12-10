/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.data;

import org.apache.fineract.fraud.engine.service.FraudEngineUrls;

/**
 * The fraud engine connection in use for a tenant: the stored setting, or the properties when no base URL is stored.
 * Holds the API key, so it is never serialized or logged; {@link #toData()} is what the API returns.
 */
public final class FraudEngineConnection {

    public enum Source {
        SETTING, PROPERTIES, NONE
    }

    private final String baseUrl;
    private final String apiKey;
    private final Source source;

    public FraudEngineConnection(String baseUrl, String apiKey, Source source) {
        this.baseUrl = baseUrl == null ? "" : baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey;
        this.source = source;
    }

    public String baseUrl() {
        return baseUrl;
    }

    public String apiKey() {
        return apiKey;
    }

    public Source source() {
        return source;
    }

    public boolean apiKeySet() {
        return !apiKey.isBlank();
    }

    /** A valid http(s) base URL and a key. */
    public boolean configured() {
        return apiKeySet() && FraudEngineUrls.isValid(baseUrl);
    }

    public FraudEngineConnectionData toData() {
        return new FraudEngineConnectionData(baseUrl, apiKeySet(), configured(), source.name());
    }

    @Override
    public String toString() {
        return "FraudEngineConnection[source=" + source + ", configured=" + configured() + "]";
    }
}
