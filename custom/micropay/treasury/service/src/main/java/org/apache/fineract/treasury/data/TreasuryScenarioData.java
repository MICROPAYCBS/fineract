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

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** A stress scenario version with its shocks. */
public record TreasuryScenarioData(Long id, String code, String name, int version, String status, String scenarioType, String severity,
        LocalDate effectiveDate, String description, Long createdBy, Long lastModifiedBy, Long activatedBy, LocalDate activatedOnDate,
        List<Shock> shocks) {

    @Schema(name = "TreasuryScenarioShock")

    public record Shock(int seq, String type, String label, String source, String lineCode, Long productId, String bucketCode, String side,
            BigDecimal factor, String assetClass, String fundingSourceType, Long fundingLineId) {
    }
}
