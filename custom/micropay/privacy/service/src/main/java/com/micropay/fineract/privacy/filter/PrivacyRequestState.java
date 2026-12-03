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
