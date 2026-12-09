/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ruleset.service;

public final class FraudRuleSetConstants {

    public static final String ENTITY = "FRAUDRULESET";
    public static final String RESOURCE = "fraudruleset";

    public static final String ACTION_CREATE = "CREATE";
    public static final String ACTION_UPDATE = "UPDATE";
    public static final String ACTION_DELETE = "DELETE";
    public static final String ACTION_SUBMIT = "SUBMIT";
    public static final String ACTION_APPROVE = "APPROVE";
    public static final String ACTION_REJECT = "REJECT";
    public static final String ACTION_CANCEL = "CANCEL";

    /** Stored statuses. An APPROVED version shows as SCHEDULED, ACTIVE or RETIRED by its effective time. */
    public static final String DRAFT = "DRAFT";
    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String CANCELLED = "CANCELLED";
    public static final String SCHEDULED = "SCHEDULED";
    public static final String ACTIVE = "ACTIVE";
    public static final String RETIRED = "RETIRED";

    public static final String DESCRIPTION_PARAM = "description";
    public static final String SETTINGS_PARAM = "settings";
    public static final String EFFECTIVE_FROM_PARAM = "effectiveFrom";
    public static final String REASON_PARAM = "reason";

    public static final int DESCRIPTION_MAX_LENGTH = 300;
    public static final int REASON_MAX_LENGTH = 500;

    private FraudRuleSetConstants() {}
}
