/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy;

/** Names shared by the privacy module's filters, services and API. */
public final class PrivacyConstants {

    public static final String MODULE_ENABLED_PROPERTY = "fineract.module.privacy.enabled";

    /** Sees clients' personal data in full. */
    public static final String READ_CLIENTPII = "READ_CLIENTPII";
    public static final String CLIENTPII_ENTITY = "CLIENTPII";
    public static final String REVEAL_ACTION = "REVEAL";
    public static final String ACCESS_LOG_ENTITY = "PRIVACYACCESSLOG";
    /** Clients' consent records: READ_, CREATE_ (give) and WITHDRAW_CLIENTCONSENT. */
    public static final String CONSENT_ENTITY = "CLIENTCONSENT";

    /** Added to a JSON object whose values were masked: the names of those fields. */
    public static final String MASKED_FIELDS = "maskedFields";
    /** Added beside a masked date of birth: its year. */
    public static final String BIRTH_YEAR_SUFFIX = "Year";

    public static final String REASON_PARAM = "reason";
    public static final int REASON_MAX_LENGTH = 500;

    private PrivacyConstants() {}
}
