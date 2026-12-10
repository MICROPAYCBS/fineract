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
import java.util.List;

/**
 * Request bodies of assumption sets, ladder items and runs, for the OpenAPI document only. The fields mirror what
 * {@code TreasuryLiquidityDataValidator} reads.
 */
final class TreasuryLiquidityApiResourceSwagger {

    private TreasuryLiquidityApiResourceSwagger() {}

    @Schema(description = "PostTreasuryAssumptionsRequest")
    public static final class PostTreasuryAssumptionsRequest {

        private PostTreasuryAssumptionsRequest() {}

        @Schema(example = "BASE", description = "Required; letters, digits, - and _ only, 50 at most. An existing code gets its next version")
        public String code;
        @Schema(example = "Base behavioural assumptions", description = "Required; 150 characters at most")
        public String name;
        @Schema(example = "2026-10-01", description = "Required")
        public String effectiveDate;
        @Schema(example = "Approved by ALCO", description = "Optional; 1000 characters at most")
        public String description;
        @Schema(description = "The assumptions of the set")
        public List<PostTreasuryAssumptionsRequestAssumption> assumptions;
        @Schema(example = "yyyy-MM-dd", description = "Pattern of effectiveDate; ISO when not sent")
        public String dateFormat;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryAssumptionsRequestAssumption")
    public static final class PostTreasuryAssumptionsRequestAssumption {

        private PostTreasuryAssumptionsRequestAssumption() {}

        @Schema(example = "RUN_OFF", description = "Required: RUN_OFF, CORE_SHARE, PREPAYMENT, ROLLOVER, ARREARS_HAIRCUT, DRAWDOWN, FLOAT_DEMAND, REPRICING_DIST or REPRICING_NON_SENSITIVE")
        public String type;
        @Schema(example = "SAVINGS", description = "Required: OPENING, LOANS, TERM_DEPOSITS, SAVINGS, DEALS, AGENT_FLOAT, COMMITMENTS, FIXED or TOTAL; which ones depend on type")
        public String source;
        @Schema(example = "1", description = "Optional product the assumption is limited to")
        public Long productId;
        @Schema(example = "D0_7", description = "RUN_OFF and REPRICING_DIST only, and required for them: a bucket code of the rule set")
        public String bucketCode;
        @Schema(example = "0", description = "Required for ARREARS_HAIRCUT, REPRICING_NON_SENSITIVE and FLOAT_DEMAND (1 to 366)")
        public Integer minDays;
        @Schema(example = "30", description = "Optional; not below minDays")
        public Integer maxDays;
        @Schema(example = "10", description = "Required; percent (0 to 100), or a scale for FLOAT_DEMAND")
        public BigDecimal rate;
    }

    @Schema(description = "PutTreasuryAssumptionsIdRequest")
    public static final class PutTreasuryAssumptionsIdRequest {

        private PutTreasuryAssumptionsIdRequest() {}

        @Schema(example = "Base behavioural assumptions", description = "150 characters at most")
        public String name;
        @Schema(example = "2026-10-01")
        public String effectiveDate;
        @Schema(example = "Approved by ALCO", description = "1000 characters at most")
        public String description;
        @Schema(description = "Replaces every assumption of the set")
        public List<PostTreasuryAssumptionsRequestAssumption> assumptions;
        @Schema(example = "yyyy-MM-dd", description = "Pattern of effectiveDate; ISO when not sent")
        public String dateFormat;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryAssumptionsIdRequest")
    public static final class PostTreasuryAssumptionsIdRequest {

        private PostTreasuryAssumptionsIdRequest() {}

        @Schema(example = "Approved by ALCO", description = "activate: optional; 1000 characters at most")
        public String note;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryLadderItemsRequest")
    public static final class PostTreasuryLadderItemsRequest {

        private PostTreasuryLadderItemsRequest() {}

        @Schema(example = "Payroll", description = "Required; 150 characters at most")
        public String name;
        @Schema(example = "OUTFLOW", description = "Required: INFLOW or OUTFLOW")
        public String direction;
        @Schema(example = "50000000", description = "Required, above 0")
        public BigDecimal amount;
        @Schema(example = "UGX", description = "Required; three-letter currency code")
        public String currencyCode;
        @Schema(example = "1", description = "Optional office")
        public Long officeId;
        @Schema(example = "2026-10-28", description = "A one-off date; exactly one of oneOffDate and dayOfMonth")
        public String oneOffDate;
        @Schema(example = "28", description = "Day of every month, 1 to 31; exactly one of oneOffDate and dayOfMonth")
        public Integer dayOfMonth;
        @Schema(example = "2026-10-01", description = "Required")
        public String activeFrom;
        @Schema(example = "2027-09-30", description = "Optional; not before activeFrom")
        public String activeTo;
        @Schema(example = "yyyy-MM-dd", description = "Pattern of the dates; ISO when not sent")
        public String dateFormat;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryRunsRequest")
    public static final class PostTreasuryRunsRequest {

        private PostTreasuryRunsRequest() {}

        @Schema(example = "LADDER", description = "LADDER (default), RATIOS, RETURN, STRESS or REPRICING; the type query parameter wins")
        public String type;
        @Schema(example = "2026-10-16", description = "Default the business date")
        public String asOfDate;
        @Schema(example = "UGX", description = "Three-letter currency code; required unless sourceRunId is given")
        public String currencyCode;
        @Schema(example = "1", description = "Optional office")
        public Long officeId;
        @Schema(example = "1", description = "Default the default rule set")
        public Long ruleSetId;
        @Schema(example = "1", description = "Default the active assumption set")
        public Long assumptionSetId;
        @Schema(example = "10", description = "RATIOS: the ladder run; RETURN: the ratios run; STRESS: the ladder run. By default the scope's")
        public Long sourceRunId;
        @Schema(example = "2", description = "STRESS only, and required for it: an active scenario")
        public Long scenarioId;
        @Schema(example = "200,-200", description = "REPRICING only: rate shocks in basis points, comma-separated (default 200,-200)")
        public String shocks;
        @Schema(example = "yyyy-MM-dd", description = "Pattern of asOfDate; ISO when not sent")
        public String dateFormat;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryRunsIdRequest")
    public static final class PostTreasuryRunsIdRequest {

        private PostTreasuryRunsIdRequest() {}

        @Schema(example = "Submitted to the regulator", description = "submit: optional; 1000 characters at most")
        public String note;
        @Schema(example = "en")
        public String locale;
    }
}
