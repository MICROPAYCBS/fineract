/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.hold.service;

public final class FraudHoldConstants {

    public static final String MODULE_ENABLED_PROPERTY = "fineract.module.fraud.enabled";
    public static final String ENTITY_NAME = "FRAUD_HOLD";
    public static final String RESOURCE_NAME = "fraudhold";

    public static final String ENTITY_TYPE_PARAM = "entityType";
    public static final String ENTITY_ID_PARAM = "entityId";
    public static final String REASON_PARAM = "reason";
    public static final String SOURCE_PARAM = "source";
    public static final String EXTERNAL_REFERENCE_PARAM = "externalReference";
    public static final String NOTE_PARAM = "note";

    public static final int REASON_MAX_LENGTH = 500;
    public static final int EXTERNAL_REFERENCE_MAX_LENGTH = 100;

    private FraudHoldConstants() {}
}
