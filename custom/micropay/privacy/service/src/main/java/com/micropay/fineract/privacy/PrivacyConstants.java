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
