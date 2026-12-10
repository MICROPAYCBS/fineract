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

public record TreasuryReconMatchData(Long id, Long treasuryAccountId, String rule, String status, Long matchedBy, LocalDate matchedOnDate,
        Long reasonCodeValueId, String reason, String note, String adjustmentTransactionId, Long unmatchedBy, LocalDate unmatchedOnDate,
        String unmatchReason, List<Item> items) {

    @Schema(name = "TreasuryReconMatchItem")

    public record Item(Long statementLineId, Long journalEntryId, BigDecimal amount) {
    }
}
