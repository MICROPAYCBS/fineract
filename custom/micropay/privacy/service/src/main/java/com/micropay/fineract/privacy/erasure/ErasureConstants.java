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

/** Names used by the erasure of closed customers' personal data. */
public final class ErasureConstants {

    /** Erasure requests: READ_, REQUEST_, APPROVE_ and REJECT_PRIVACYERASURE. */
    public static final String ENTITY = "PRIVACYERASURE";
    public static final String REQUEST = "REQUEST";
    public static final String APPROVE = "APPROVE";
    public static final String REJECT = "REJECT";
    /** Legal hold on a customer's data: SET_LEGALHOLD (placing and releasing it). */
    public static final String LEGAL_HOLD_ENTITY = "LEGALHOLD";
    public static final String SET = "SET";

    /** Global configuration (per tenant): years a closed customer's data is kept. */
    public static final String RETENTION_CONFIG = "privacy-retention-years";
    public static final int DEFAULT_RETENTION_YEARS = 10;

    public static final String STATUS_QUEUED = "QUEUED";
    public static final String STATUS_REQUESTED = "REQUESTED";
    public static final String STATUS_ERASED = "ERASED";
    public static final String STATUS_REJECTED = "REJECTED";

    public static final String SCRUB_PENDING = "PENDING";
    public static final String SCRUB_DONE = "DONE";
    public static final String SCRUB_NOT_CONFIGURED = "NOT_CONFIGURED";

    public static final String REASON_PARAM = "reason";
    public static final String NOTE_PARAM = "note";
    public static final String ACTIVE_PARAM = "active";
    public static final int TEXT_MAX_LENGTH = 500;

    /** The name an erased customer is given. */
    public static String erasedName(Long clientId) {
        return "Erased client " + clientId;
    }

    /** What replaces erased free text (notes, messages). */
    public static final String ERASED_TEXT = "[Erased]";

    private ErasureConstants() {}
}
