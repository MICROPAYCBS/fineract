/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.data;

/**
 * A country (a value of the COUNTRY code) and its risk level, NONE when it is not on the list.
 */
public record CountryRiskData(Long countryId, String countryName, String riskLevel, String source, String listDate, boolean confirmed,
        String notes, String lastModifiedBy, String lastModifiedOn) {
}
