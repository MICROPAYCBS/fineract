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

public record TreasuryRuleSetData(Long id, String code, String name, int version, LocalDate effectiveDate, String status, boolean isDefault,
        String description, Long createdBy, Long lastEditedBy, Long activatedBy, LocalDate activatedOnDate, List<BucketData> buckets,
        List<RatioData> ratios, List<AssetClassData> assetClasses, String returnFrequency) {

    public record BucketData(int seq, String code, String label, int fromDay, Integer toDay) {
    }

    public record RatioData(int seq, String code, String name, String direction, BigDecimal limit, BigDecimal warning, boolean inReturn,
            String numeratorLabel, String denominatorLabel, String description, List<ComponentData> components) {
    }

    public record ComponentData(String part, int seq, String type, String label, Long glAccountId, String glCodePrefix, String glCodeFrom,
            String glCodeTo, String assetClass, String ladderMetric, Integer metricDays, int sign, BigDecimal weight) {
    }

    public record AssetClassData(String code, String label, boolean liquid, List<String> accountTypes, List<String> instrumentKinds,
            List<Long> dealTypeIds, Integer maxMaturityDays, BigDecimal haircut, List<String> classifications) {
    }
}
