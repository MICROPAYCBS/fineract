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
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.treasury.domain.TreasuryAssumption;
import org.apache.fineract.treasury.domain.TreasuryAssumptionSet;

public record TreasuryAssumptionSetData(Long id, String code, String name, int version, LocalDate effectiveDate, String status,
        String description, Long createdBy, Long lastEditedBy, Long activatedBy, LocalDate activatedOnDate,
        List<AssumptionData> assumptions) {

    public record AssumptionData(Long id, String type, String source, Long productId, String bucketCode, Integer minDays, Integer maxDays,
            BigDecimal rate) {
    }

    public static TreasuryAssumptionSetData from(final TreasuryAssumptionSet set, final List<TreasuryAssumption> rows) {
        return new TreasuryAssumptionSetData(set.getId(), set.getCode(), set.getName(), set.getVersion(), set.getEffectiveDate(),
                set.getStatus().name(), set.getDescription(), set.getCreatedBy(), set.getLastEditedBy(), set.getActivatedBy(),
                set.getActivatedOnDate(), rows.stream().map(r -> new AssumptionData(r.getId(), r.getAssumptionType().name(),
                        r.getSource().name(), r.getProductId(), r.getBucketCode(), r.getMinDays(), r.getMaxDays(), r.getRate())).toList());
    }
}
