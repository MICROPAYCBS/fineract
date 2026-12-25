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

/**
 * A deal as it would be captured, without saving it: its pricing, its cash flows and what it would do to the
 * counterparty's limit. A deal the capture would refuse (bad terms, inactive type or counterparty) is refused the same
 * way; one above the limit is shown with its outcome rather than refused.
 */
public record TreasuryDealPreviewData(String currencyCode, Long officeId, String dayCount, int frequency, BigDecimal consideration,
        BigDecimal accruedInterestPurchased, BigDecimal premium, BigDecimal discount, BigDecimal exposureAmount, List<Cashflow> cashflows,
        Limit limit) {

    @Schema(name = "TreasuryDealPreviewCashflow")

    public record Cashflow(int sequence, String flowType, LocalDate periodStart, LocalDate periodEnd, LocalDate dueDate, BigDecimal amount,
            BigDecimal principalOutstanding) {
    }

    /**
     * The counterparty limit check of an asset deal (null for a liability): OK, WARNING or EXCEEDED, with the exposure
     * after the deal, in the currency of the limit (exposureCurrencyCode; the deal's without a limit); referralAllowed
     * says whether a deal above the limit would be held for an over-limit approval rather than refused.
     */
    public record Limit(String outcome, String exposureCurrencyCode, BigDecimal exposureAfter, BigDecimal utilisation, BigDecimal available,
            BigDecimal exposureLimit, BigDecimal warningPercent, boolean referralAllowed) {
    }
}
