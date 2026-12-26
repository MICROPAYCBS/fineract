/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.subindustry.data;

/**
 * What a customer form needs to offer or name a sub-industry; no risk or limit values, so any signed-in user may read
 * it.
 */
public record SubIndustryOptionData(Long id, String subIndustryCode, String subIndustryName, String industryName, String sectorName,
        boolean active) {
}
