/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ubo.data;

import java.math.BigDecimal;

/**
 * A beneficial owner of an organisation customer. Status is ACTIVE or INACTIVE.
 */
public record UboData(Long id, Long clientId, String uboName, BigDecimal ownershipPercentage, Long identificationTypeId,
        String identificationTypeName, String identificationNumber, Long nationalityCountryId, String nationalityCountryName, boolean pep,
        String status, String createdByUsername, String createdOn, String lastModifiedByUsername, String lastModifiedOn) {

    public static final String ACTIVE = "ACTIVE";
    public static final String INACTIVE = "INACTIVE";

    public boolean isActive() {
        return ACTIVE.equals(status);
    }
}
