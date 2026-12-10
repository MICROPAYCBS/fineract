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

/** A stored regulatory liquidity return; {@code provisional} until MICROPAY confirms the layout (Q7). */
public record TreasuryReturnData(Long runId, String layout, boolean provisional, LocalDate asOfDate, String currencyCode, Long officeId,
        String ruleSetCode, int ruleSetVersion, Integer assumptionSetVersion, Long ratiosRunId, Long ladderRunId, String status,
        Long submittedBy, LocalDate submittedOnDate, List<Line> lines) {

    @Schema(name = "TreasuryReturnLine")

    public record Line(int seq, String section, String lineCode, String label, BigDecimal amount, String text) {
    }
}
