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
 * Request bodies of transfers and treasury settings, for the OpenAPI document only. The fields mirror what
 * {@code TreasuryWorkflowDataValidator} reads.
 */
final class TreasuryTransferApiResourceSwagger {

    private TreasuryTransferApiResourceSwagger() {}

    @Schema(description = "PostTreasuryTransfersRequest")
    public static final class PostTreasuryTransfersRequest {

        private PostTreasuryTransfersRequest() {}

        @Schema(example = "1", description = "Required; an active treasury account")
        public Long fromAccountId;
        @Schema(example = "2", description = "Required; an active treasury account in the same currency, not fromAccountId")
        public Long toAccountId;
        @Schema(example = "10000000", description = "Required, above 0")
        public BigDecimal amount;
        @Schema(example = "2026-10-16", description = "Optional")
        public String transferDate;
        @Schema(example = "TRF-2026-0042", description = "Optional; 100 characters at most")
        public String reference;
        @Schema(example = "Vault replenishment", description = "Optional; 500 characters at most")
        public String description;
        @Schema(example = "yyyy-MM-dd", description = "Pattern of transferDate; ISO when not sent")
        public String dateFormat;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryTransfersTransferIdRequest")
    public static final class PostTreasuryTransfersTransferIdRequest {

        private PostTreasuryTransfersTransferIdRequest() {}

        @Schema(example = "2026-10-16", description = "approve, send, receive, cancel and reverse: optional")
        public String transactionDate;
        @Schema(example = "Cash collected by the courier", description = "approve, send, receive, cancel and reverse: optional; 500 characters at most")
        public String note;
        @Schema(example = "Sent to the wrong branch", description = "reverse: required; others: optional; 500 characters at most")
        public String reason;
        @Schema(example = "yyyy-MM-dd", description = "Pattern of transactionDate; ISO when not sent")
        public String dateFormat;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PutTreasurySettingsRequest")
    public static final class PutTreasurySettingsRequest {

        private PutTreasurySettingsRequest() {}

        @Schema(example = "UGX", description = "Required; the currency whose settings change. At least one other field must be sent")
        public String currencyCode;
        @Schema(example = "45", description = "GL account of cash in transit")
        public Long cashInTransitGlAccountId;
        @Schema(example = "3", description = "An active payment type")
        public Long floatPaymentTypeId;
        @Schema(example = "false")
        public Boolean allowInsufficientBalance;
        @Schema(example = "true", description = "Automatic matching by reference")
        public Boolean reconReferenceRule;
        @Schema(example = "true", description = "Automatic matching on the same date")
        public Boolean reconSameDateRule;
        @Schema(example = "true", description = "Automatic matching within reconWindowDays")
        public Boolean reconWindowRule;
        @Schema(example = "3", description = "0 to 31")
        public Integer reconWindowDays;
        @Schema(example = "false")
        public Boolean allowLimitReferral;
        @Schema(example = "true")
        public Boolean autoSettleCashflows;
        @Schema(example = "5", description = "0 to 31")
        public Integer rolloverWindowDays;
        @Schema(example = "7", description = "0 to 366")
        public Integer stalePriceDays;
    }
}
