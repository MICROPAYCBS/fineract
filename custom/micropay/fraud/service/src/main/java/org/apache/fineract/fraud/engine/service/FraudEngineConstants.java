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

/** The fraud engine connection setting and the proxy to the engine's API. */
public final class FraudEngineConstants {

    /** Command entity and permission suffix: READ_FRAUDENGINE, UPDATE_FRAUDENGINE. */
    public static final String ENTITY = "FRAUDENGINE";
    public static final String RESOURCE = "fraudengine";
    public static final String ACTION_UPDATE = "UPDATE";

    /** The rows in c_external_service / c_external_service_properties (micropay_fraud_0009_engine_connection.xml). */
    public static final String EXTERNAL_SERVICE_NAME = "FRAUD_ENGINE";
    public static final String PROPERTY_BASE_URL = "base_url";
    public static final String PROPERTY_API_KEY = "api_key";

    public static final String BASE_URL_PARAM = "baseUrl";
    public static final String API_KEY_PARAM = "apiKey";
    public static final String API_KEY_CHANGED = "apiKeyChanged";

    public static final int BASE_URL_MAX_LENGTH = 500;
    public static final int API_KEY_MAX_LENGTH = 500;

    /** Fallbacks when no base URL is stored: the fraud module's properties, then the privacy module's (legacy). */
    public static final String ENGINE_URL_PROPERTY = "fineract.module.fraud.engine-url";
    public static final String ENGINE_API_KEY_PROPERTY = "fineract.module.fraud.engine-api-key";
    public static final String LEGACY_ENGINE_URL_PROPERTY = "fineract.module.privacy.fraud-engine-url";
    public static final String LEGACY_ENGINE_API_KEY_PROPERTY = "fineract.module.privacy.fraud-engine-api-key";

    /** userMessageGlobalisationCode of the proxy's errors. */
    public static final String ERROR_UNCONFIGURED = "error.msg.fraud.engine.unconfigured";
    public static final String ERROR_UNREACHABLE = "error.msg.fraud.engine.unreachable";
    public static final String ERROR_REJECTED = "error.msg.fraud.engine.rejected";
    public static final String ERROR_NOT_FOUND = "error.msg.fraud.engine.not.found";
    public static final String ERROR_BAD_REQUEST = "error.msg.fraud.engine.bad.request";
    public static final String ERROR_FAILED = "error.msg.fraud.engine.failed";

    private FraudEngineConstants() {}
}
