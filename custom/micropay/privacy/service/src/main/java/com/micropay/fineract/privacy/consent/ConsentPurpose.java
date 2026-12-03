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
