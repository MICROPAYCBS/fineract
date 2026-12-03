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
