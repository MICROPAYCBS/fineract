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
 * Request bodies of statement imports, line explanations and reconciliation matches, for the OpenAPI document only. The
 * fields mirror what {@code TreasuryStatementDataValidator} reads.
 */
final class TreasuryReconciliationApiResourceSwagger {

    private TreasuryReconciliationApiResourceSwagger() {}

    @Schema(description = "PostTreasuryStatementFormatsRequest")
    public static final class PostTreasuryStatementFormatsRequest {

        private PostTreasuryStatementFormatsRequest() {}

        @Schema(example = "STANBIC_CSV", description = "Required; letters, digits, - and _ only, 50 at most")
        public String code;
        @Schema(example = "Stanbic CSV export", description = "Required; 150 characters at most")
        public String name;
        @Schema(example = "CSV", description = "Required: CSV or MT940")
        public String formatType;
        @Schema(example = ",", description = "CSV: one character")
        public String delimiter;
        @Schema(example = "1", description = "CSV: header rows to skip, 0 to 20")
        public Integer headerRows;
        @Schema(example = "dd/MM/yyyy", description = "CSV: pattern of the file's dates")
        public String dateFormat;
        @Schema(example = ".", description = "CSV: . or ,")
        public String decimalSeparator;
        @Schema(example = "1", description = "CSV: 1-based column number or header name")
        public String dateColumn;
        @Schema(example = "2", description = "CSV, optional: 1-based column number or header name")
        public String valueDateColumn;
        @Schema(example = "3", description = "CSV, optional: 1-based column number or header name")
        public String descriptionColumn;
        @Schema(example = "4", description = "CSV, optional: 1-based column number or header name")
        public String referenceColumn;
        @Schema(example = "5", description = "CSV: with creditColumn, instead of amountColumn; 1-based column number or header name")
        public String debitColumn;
        @Schema(example = "6", description = "CSV: with debitColumn, instead of amountColumn; 1-based column number or header name")
        public String creditColumn;
        @Schema(example = "5", description = "CSV: a signed amount column, instead of debitColumn and creditColumn")
        public String amountColumn;
        @Schema(example = "7", description = "CSV, optional: 1-based column number or header name")
        public String balanceColumn;
        @Schema(example = "false", description = "CSV, optional: flips the sign of the amounts")
        public Boolean invertAmount;
        @Schema(example = "true", description = "false retires the format")
        public Boolean active;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryStatementsRequest")
    public static final class PostTreasuryStatementsRequest {

        private PostTreasuryStatementsRequest() {}

        @Schema(example = "1", description = "Required")
        public Long treasuryAccountId;
        @Schema(example = "STANBIC_CSV", description = "Required; code of a statement import format, 50 characters at most")
        public String formatCode;
        @Schema(example = "stanbic-2026-10-16.csv", description = "Optional; 255 characters at most")
        public String fileName;
        @Schema(example = "RGF0ZSxEZXNjcmlwdGlvbixBbW91bnQK", description = "Required; the statement file, base64")
        public String content;
        @Schema(example = "1500000", description = "Needed only when the file has none")
        public BigDecimal openingBalance;
        @Schema(example = "1750000", description = "Needed only when the file has none")
        public BigDecimal closingBalance;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryStatementsLinesLineIdRequest")
    public static final class PostTreasuryStatementsLinesLineIdRequest {

        private PostTreasuryStatementsLinesLineIdRequest() {}

        @Schema(example = "BANK_CHARGE", description = "explain: required; BANK_CHARGE, INTEREST, TIMING, BANK_ERROR, OTHER or a code value id")
        public String reasonCode;
        @Schema(example = "Monthly ledger fee", description = "explain: optional; 500 characters at most")
        public String note;
        @Schema(example = "40", description = "explain: optional; posts an adjusting entry against the treasury account's GL account")
        public Long glAccountId;
        @Schema(example = "2026-10-16", description = "explain: only with glAccountId; default the line's date")
        public String transactionDate;
        @Schema(example = "yyyy-MM-dd", description = "Pattern of transactionDate; ISO when not sent")
        public String dateFormat;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryReconciliationMatchesRequest")
    public static final class PostTreasuryReconciliationMatchesRequest {

        private PostTreasuryReconciliationMatchesRequest() {}

        @Schema(example = "[101, 102]", description = "Required, not empty; statement line ids of one treasury account")
        public List<Long> lineIds;
        @Schema(example = "[5001]", description = "Required, not empty; journal entry ids whose total equals the lines'")
        public List<Long> journalEntryIds;
        @Schema(example = "Two deposits banked together", description = "Optional; 500 characters at most")
        public String note;
    }

    @Schema(description = "DeleteTreasuryReconciliationMatchesMatchIdRequest")
    public static final class DeleteTreasuryReconciliationMatchesMatchIdRequest {

        private DeleteTreasuryReconciliationMatchesMatchIdRequest() {}

        @Schema(example = "Matched to the wrong entry", description = "Required; 500 characters at most")
        public String reason;
    }
}
