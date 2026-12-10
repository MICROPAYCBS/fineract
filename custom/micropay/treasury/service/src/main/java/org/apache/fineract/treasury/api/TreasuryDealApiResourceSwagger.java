/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * Request bodies of counterparties, deal types and deals, for the OpenAPI document only. The fields mirror what
 * {@code TreasuryDealDataValidator} and {@code TreasuryHoldingDataValidator} read.
 */
final class TreasuryDealApiResourceSwagger {

    private TreasuryDealApiResourceSwagger() {}

    @Schema(description = "PostTreasuryCounterpartiesRequest")
    public static final class PostTreasuryCounterpartiesRequest {

        private PostTreasuryCounterpartiesRequest() {}

        @Schema(example = "Stanbic Bank Uganda", description = "Required; 150 characters at most")
        public String name;
        @Schema(example = "STANBIC", description = "Required; letters, digits, - and _ only, 30 at most")
        public String shortCode;
        @Schema(example = "BANK", description = "Required: BANK, DFI, CENTRAL_BANK, MOBILE_NETWORK_OPERATOR, GOVERNMENT or OTHER")
        public String counterpartyType;
        @Schema(example = "AA", description = "Optional free-text rating; 50 characters at most")
        public String rating;
        @Schema(example = "12", description = "Optional code value of the TreasuryCounterpartyRating code")
        public Long ratingCodeValueId;
        @Schema(example = "500000000", description = "Optional exposure limit; needs limitCurrencyCode")
        public BigDecimal exposureLimit;
        @Schema(example = "UGX", description = "Three-letter currency of exposureLimit")
        public String limitCurrencyCode;
        @Schema(example = "80", description = "Optional warning level, percent of the limit (above 0, at most 100; default 80)")
        public BigDecimal warningPercent;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryDealTypesRequest")
    public static final class PostTreasuryDealTypesRequest {

        private PostTreasuryDealTypesRequest() {}

        @Schema(example = "TBILL91", description = "Required; letters, digits, - and _ only, 50 at most")
        public String code;
        @Schema(example = "91-day Treasury bill", description = "Required; 150 characters at most")
        public String name;
        @Schema(example = "TREASURY_BILL", description = "Required: MONEY_MARKET_PLACEMENT, FIXED_DEPOSIT_PLACED, TREASURY_BILL, GOVERNMENT_BOND, BORROWING or CREDIT_LINE_DRAWDOWN")
        public String instrumentKind;
        @Schema(example = "DISCOUNT_YIELD", description = "SIMPLE, DISCOUNT_YIELD or COUPON")
        public String interestMethod;
        @Schema(example = "ACT_365", description = "ACT_365, ACT_360, THIRTY_360 or ACT_ACT")
        public String defaultDayCount;
        @Schema(example = "0", description = "Payments a year: 0, 1, 2, 4 or 12")
        public Integer defaultFrequency;
        @Schema(example = "10", description = "GL account id")
        public Long principalGlAccountId;
        @Schema(example = "11", description = "GL account id")
        public Long interestReceivableGlAccountId;
        @Schema(example = "12", description = "GL account id")
        public Long interestPayableGlAccountId;
        @Schema(example = "13", description = "GL account id")
        public Long interestIncomeGlAccountId;
        @Schema(example = "14", description = "GL account id")
        public Long interestExpenseGlAccountId;
        @Schema(example = "15", description = "GL account id")
        public Long premiumGlAccountId;
        @Schema(example = "16", description = "GL account id")
        public Long discountGlAccountId;
        @Schema(example = "17", description = "GL account id")
        public Long feeIncomeGlAccountId;
        @Schema(example = "18", description = "GL account id")
        public Long feeExpenseGlAccountId;
        @Schema(example = "19", description = "GL account id")
        public Long deferredFeeGlAccountId;
        @Schema(example = "20", description = "GL account id")
        public Long realisedGainGlAccountId;
        @Schema(example = "21", description = "GL account id")
        public Long realisedLossGlAccountId;
        @Schema(example = "22", description = "GL account id")
        public Long fairValueAdjustmentGlAccountId;
        @Schema(example = "23", description = "GL account id")
        public Long fairValueGainGlAccountId;
        @Schema(example = "24", description = "GL account id")
        public Long fairValueLossGlAccountId;
        @Schema(example = "25", description = "GL account id")
        public Long fairValueReserveGlAccountId;
        @Schema(example = "26", description = "GL account id")
        public Long impairmentExpenseGlAccountId;
        @Schema(example = "27", description = "GL account id")
        public Long eclAllowanceGlAccountId;
        @Schema(example = "true", description = "false retires the deal type")
        public Boolean active;
        @Schema(example = "AMORTISE", description = "EXPENSE_IMMEDIATELY or AMORTISE")
        public String feeMethod;
        @Schema(example = "EFFECTIVE_INTEREST", description = "EFFECTIVE_INTEREST or STRAIGHT_LINE")
        public String amortisationMethod;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryDealsRequest")
    public static final class PostTreasuryDealsRequest {

        private PostTreasuryDealsRequest() {}

        @Schema(example = "1", description = "Required")
        public Long dealTypeId;
        @Schema(example = "1", description = "Required")
        public Long counterpartyId;
        @Schema(example = "1", description = "Required; the treasury account the deal settles through")
        public Long settlementAccountId;
        @Schema(example = "BOU-TB-2026-0412", description = "Optional; 100 characters at most")
        public String externalReference;
        @Schema(example = "UG0000001234", description = "Optional 12-character ISIN")
        public String isin;
        @Schema(example = "2026-10-16", description = "Required")
        public String tradeDate;
        @Schema(example = "2026-10-16", description = "Required; not before tradeDate")
        public String valueDate;
        @Schema(example = "2027-01-15", description = "Required; after valueDate")
        public String maturityDate;
        @Schema(example = "2025-01-15", description = "Bonds only; not after valueDate")
        public String issueDate;
        @Schema(example = "100000000", description = "Required; principal or face value")
        public BigDecimal amount;
        @Schema(example = "12.5", description = "Required; rate, yield or coupon, percent")
        public BigDecimal rate;
        @Schema(example = "98.75", description = "Bonds only, and required for them")
        public BigDecimal cleanPrice;
        @Schema(example = "0", description = "Optional fees")
        public BigDecimal fees;
        @Schema(example = "ACT_365", description = "ACT_365, ACT_360, THIRTY_360 or ACT_ACT; default the deal type's")
        public String dayCount;
        @Schema(example = "0", description = "Payments a year: 0, 1, 2, 4 or 12; default the deal type's")
        public Integer frequency;
        @Schema(example = "false", description = "Borrowings and drawdowns only, with a frequency")
        public Boolean amortising;
        @Schema(example = "AMORTISED_COST", description = "AMORTISED_COST, FVOCI or FVTPL")
        public String classification;
        @Schema(example = "Primary auction", description = "Optional; 1000 characters at most")
        public String notes;
        @Schema(example = "false")
        public Boolean rolloverPreApproved;
        @Schema(example = "yyyy-MM-dd", description = "Pattern of the dates; ISO when not sent")
        public String dateFormat;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryDealsDealIdRequest")
    public static final class PostTreasuryDealsDealIdRequest {

        private PostTreasuryDealsDealIdRequest() {}

        @Schema(example = "CONF-2026-0012", description = "confirm (also accepted by approve, reject, cancel and settle); 100 characters at most")
        public String confirmationReference;
        @Schema(example = "Counterparty withdrew", description = "reject and cancel (optional); terminate, releasePledge and setEclStage (required); pledge (optional); 500 characters at most")
        public String reason;
        @Schema(example = "Checked against the auction results", description = "approve, reject, confirm, cancel, settle, settleCashflow, terminate, rollover and recalculateEcl; optional, 1000 characters at most")
        public String note;
        @Schema(example = "5", description = "settleCashflow: required, the cash flow to settle")
        public Long cashflowId;
        @Schema(example = "25000000", description = "settleCashflow: optional, default what is left of the cash flow. pledge: required, the nominal pledged")
        public BigDecimal amount;
        @Schema(example = "2026-10-16", description = "settleCashflow and terminate: optional, default the business date")
        public String transactionDate;
        @Schema(example = "99500000", description = "terminate: required, zero or more")
        public BigDecimal proceeds;
        @Schema(example = "250000", description = "terminate: optional, zero or more")
        public BigDecimal breakCost;
        @Schema(example = "11.75", description = "rollover: required, the new rate, percent")
        public BigDecimal rate;
        @Schema(example = "2027-04-15", description = "rollover: required, the new maturity date")
        public String maturityDate;
        @Schema(example = "false", description = "rollover: optional")
        public Boolean capitaliseInterest;
        @Schema(example = "BOU-TB-2027-0101", description = "rollover: optional; 100 characters at most")
        public String externalReference;
        @Schema(example = "false", description = "rollover: optional")
        public Boolean rolloverPreApproved;
        @Schema(example = "2", description = "pledge: required, the counterparty the holding is pledged to")
        public Long pledgeeCounterpartyId;
        @Schema(example = "REPO", description = "pledge: required; REPO, BORROWING_COLLATERAL, CENTRAL_BANK_FACILITY or OTHER")
        public String purpose;
        @Schema(example = "7", description = "pledge: optional, the deal the pledge secures")
        public Long linkedDealId;
        @Schema(example = "2026-10-16", description = "pledge: optional")
        public String startDate;
        @Schema(example = "2026-11-16", description = "pledge: optional; not before startDate")
        public String expectedEndDate;
        @Schema(example = "3", description = "releasePledge: required, the pledge to release")
        public Long pledgeId;
        @Schema(example = "2026-11-16", description = "releasePledge: optional")
        public String releaseDate;
        @Schema(example = "2", description = "setEclStage: required, 1 to 3")
        public Integer stage;
        @Schema(example = "4.5", description = "setEclStage: optional manual probability of default, percent")
        public BigDecimal manualPd;
        @Schema(example = "45", description = "setEclStage: optional manual loss given default, percent")
        public BigDecimal manualLgd;
        @Schema(example = "150000", description = "setEclStage: optional manual expected credit loss; needs manualEclReason")
        public BigDecimal manualEcl;
        @Schema(example = "Issuer downgrade", description = "setEclStage: required with manualEcl; 500 characters at most")
        public String manualEclReason;
        @Schema(example = "false", description = "setEclStage: drops the deal's manual PD, LGD and ECL before applying any sent")
        public Boolean clearOverrides;
        @Schema(example = "yyyy-MM-dd", description = "settleCashflow, terminate, rollover, pledge and releasePledge: pattern of the dates; ISO when not sent")
        public String dateFormat;
        @Schema(example = "en", description = "Every command")
        public String locale;
    }
}
