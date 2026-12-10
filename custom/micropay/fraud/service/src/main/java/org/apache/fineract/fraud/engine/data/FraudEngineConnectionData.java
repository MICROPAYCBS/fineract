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

/**
 * GET /fraud/engine/connection. Never carries the API key. source: SETTING (stored for the tenant), PROPERTIES (no
 * stored base URL; the server's properties) or NONE.
 */
public record FraudEngineConnectionData(String baseUrl, boolean apiKeySet, boolean configured, String source) {
}
