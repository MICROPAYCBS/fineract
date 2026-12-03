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

/**
 * Why a customer's data cannot be erased now.
 *
 * @param code
 *            NOT_CLOSED, RETENTION, OPEN_ACCOUNTS, GUARANTOR, FRAUD_HOLD, BLACKLIST, FIA_REPORT, OPEN_ALERTS,
 *            PENDING_APPROVALS, LEGAL_HOLD or ERASED
 * @param message
 *            for staff, in plain words
 */
public record ErasureBlock(String code, String message) {
}
