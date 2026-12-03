/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
