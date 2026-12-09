/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.consent;

import java.util.Arrays;
import java.util.Locale;

/**
 * Why a client's data may be used. Each is a value of the ConsentPurpose code whose description is the name here; the
 * label can be changed in the codes, the description cannot.
 */
public enum ConsentPurpose {

    /** Running the client's accounts. Its lawful basis is the contract: recorded for information, never enforced. */
    CORE_PROCESSING, MARKETING_SMS, MARKETING_EMAIL, CREDIT_BUREAU_SHARING, THIRD_PARTY_SHARING;

    public static final String CODE_NAME = "ConsentPurpose";

    public boolean informationOnly() {
        return this == CORE_PROCESSING;
    }

    /** The purpose with this key (a code value description), or null for a purpose added by an administrator. */
    public static ConsentPurpose fromKey(String key) {
        if (key == null) {
            return null;
        }
        final String name = key.trim().toUpperCase(Locale.ROOT);
        return Arrays.stream(values()).filter(p -> p.name().equals(name)).findFirst().orElse(null);
    }
}
