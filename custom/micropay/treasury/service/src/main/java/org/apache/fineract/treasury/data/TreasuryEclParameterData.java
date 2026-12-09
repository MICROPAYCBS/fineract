/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.data;

import java.math.BigDecimal;
import org.apache.fineract.treasury.domain.TreasuryEclParameter;

public record TreasuryEclParameterData(Long id, String ratingCode, int stage, BigDecimal pd12Month, BigDecimal pdLifetime, BigDecimal lgd,
        Long updatedBy) {

    public static TreasuryEclParameterData from(final TreasuryEclParameter parameter) {
        return new TreasuryEclParameterData(parameter.getId(), parameter.getRatingCode(), parameter.getStage(), parameter.getPd12Month(),
                parameter.getPdLifetime(), parameter.getLgd(), parameter.getUpdatedBy());
    }
}
