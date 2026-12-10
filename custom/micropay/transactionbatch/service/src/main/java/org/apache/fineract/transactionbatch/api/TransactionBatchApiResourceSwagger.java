/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.transactionbatch.api;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Request bodies of transaction batches, for the OpenAPI document only. The fields mirror what
 * {@code TransactionBatchValidator} reads.
 */
final class TransactionBatchApiResourceSwagger {

    private TransactionBatchApiResourceSwagger() {}

    @Schema(description = "PostTransactionBatchesRequest")
    public static final class PostTransactionBatchesRequest {

        private PostTransactionBatchesRequest() {}

        @Schema(example = "Petty cash", description = "Required; 500 characters at most")
        public String description;
        @Schema(example = "false", description = "Required")
        public Boolean recurring;
        @Schema(example = "2026-10-16", description = "Optional; in dateFormat")
        public String effectiveDate;
        @Schema(example = "1", description = "Recurring batches: required, above 0")
        public Integer frequencyNumber;
        @Schema(example = "MONTHS", description = "Recurring batches: required; DAYS, WEEKS, MONTHS or YEARS")
        public String frequencyUnit;
        @Schema(example = "2026-11-16", description = "Recurring batches: required; in dateFormat")
        public String nextPostingDate;
        @Schema(example = "2027-10-16", description = "Recurring batches: required, not before nextPostingDate; in dateFormat")
        public String expiryDate;
        @Schema(example = "en")
        public String locale;
        @Schema(example = "yyyy-MM-dd")
        public String dateFormat;
    }

    @Schema(description = "PostTransactionBatchesBatchIdRequest: copy and submit read no fields; send an empty object")
    public static final class PostTransactionBatchesBatchIdRequest {

        private PostTransactionBatchesBatchIdRequest() {}
    }
}
