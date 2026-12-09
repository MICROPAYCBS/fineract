/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.filter;

import com.micropay.fineract.privacy.mask.PrivacyTarget;

/**
 * What the request filter learned about a request for clients' personal data, kept as a request property for the
 * response filter and the writer interceptor.
 *
 * @param target
 *            the personal data requested
 * @param userId
 *            the user
 * @param seesAll
 *            the user sees every client's data (READ_CLIENTPII or ALL_FUNCTIONS)
 * @param ipAddress
 *            where the request came from
 * @param correlationId
 *            the request's correlation id
 */
record PrivacyRequestState(PrivacyTarget target, Long userId, boolean seesAll, String ipAddress, String correlationId) {

    static final String PROPERTY = "micropay.privacy.request";
    /** Set by the response filter when the body is to be masked or read: Boolean. */
    static final String PROCESS_PROPERTY = "micropay.privacy.process";
    /** Set by the response filter: whether the client's data is masked for this user (Boolean). */
    static final String MASKED_PROPERTY = "micropay.privacy.masked";
}
