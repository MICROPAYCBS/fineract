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
package org.apache.fineract.fraud.ubo.service;

public final class UboConstants {

    public static final String ENTITY_NAME = "CLIENTUBO";
    public static final String RESOURCE_NAME = "clientubo";
    /** Ownership at or above which an owner must be listed; compliance to confirm the 25% default. */
    public static final String SIGNIFICANT_OWNERSHIP_PROPERTY = "fineract.module.fraud.ubo.significant-ownership-percent";

    public static final String IDENTIFIER_CODE_NAME = "Customer Identifier";
    public static final String COUNTRY_CODE_NAME = "COUNTRY";

    public static final String UBO_NAME_PARAM = "uboName";
    public static final String OWNERSHIP_PERCENTAGE_PARAM = "ownershipPercentage";
    public static final String IDENTIFICATION_TYPE_ID_PARAM = "identificationTypeId";
    public static final String IDENTIFICATION_NUMBER_PARAM = "identificationNumber";
    public static final String NATIONALITY_COUNTRY_ID_PARAM = "nationalityCountryId";
    public static final String PEP_PARAM = "pep";
    public static final String LOCALE_PARAM = "locale";

    public static final int UBO_NAME_MAX_LENGTH = 150;
    public static final int IDENTIFICATION_NUMBER_MAX_LENGTH = 50;

    private UboConstants() {}
}
