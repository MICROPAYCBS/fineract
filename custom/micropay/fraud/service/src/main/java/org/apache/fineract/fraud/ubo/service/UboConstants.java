/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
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
