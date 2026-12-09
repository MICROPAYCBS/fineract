/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.mask;

/** What a user looked at, as recorded in the access log. */
public enum PrivacyItem {

    PROFILE, CONTACTS, ADDRESSES, FAMILY, IDENTIFIERS, COMPLIANCE_PROFILE, DOCUMENTS, PHOTO, DATATABLE, PII_REPORT, EXPORT, REVEAL, CONSENTS, ERASURE;

    /**
     * Reveals, exports and erasures are logged every time; views once per user, client and item within the dedup
     * window.
     */
    public boolean alwaysLogged() {
        return this == REVEAL || this == EXPORT || this == ERASURE;
    }
}
