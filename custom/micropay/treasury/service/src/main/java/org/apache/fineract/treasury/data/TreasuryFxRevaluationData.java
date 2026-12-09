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
import java.time.OffsetDateTime;

/** A revaluation of a foreign currency GL balance in an office on a date. */
public record TreasuryFxRevaluationData(Long id, Long configId, Long glAccountId, Long officeId, String currencyCode, String baseCurrency,
        LocalDate revaluationDate, BigDecimal fcBalance, BigDecimal rate, LocalDate rateDate, BigDecimal baseEquivalent,
        BigDecimal movementsBase, BigDecimal priorAdjustments, BigDecimal carriedBase, BigDecimal adjustment, String status,
        String transactionId, String reversalTransactionId, Long createdBy, OffsetDateTime createdOnUtc) {
}
