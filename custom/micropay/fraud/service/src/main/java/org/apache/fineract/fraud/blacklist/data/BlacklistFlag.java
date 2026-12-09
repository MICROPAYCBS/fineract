/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.blacklist.data;

/**
 * The Y/N columns of {@code m_client_blacklist}: what an entry blocks, and the tags that describe it.
 */
public enum BlacklistFlag {

    BLOCK_ACCOUNT_OPENING("blockAccountOpening", "block_account_opening", true), //
    BLOCK_LOAN_APPLICATION("blockLoanApplication", "block_loan_application", true), //
    BLOCK_DEPOSITS("blockDeposits", "block_deposits", true), //
    BLOCK_WITHDRAWALS("blockWithdrawals", "block_withdrawals", true), //
    BLOCK_TRANSFERS("blockTransfers", "block_transfers", true), //
    BLOCK_DIGITAL_CHANNELS("blockDigitalChannels", "block_digital_channels", true), //
    BLOCK_CARD_ISSUANCE("blockCardIssuance", "block_card_issuance", true), //
    SANCTIONS_MATCH("sanctionsMatch", "sanctions_match_flag", false), //
    PEP("pep", "pep_flag", false), //
    FRAUD("fraud", "fraud_flag", false), //
    CREDIT_BUREAU("creditBureau", "credit_bureau_flag", false);

    private final String paramName;
    private final String column;
    private final boolean block;

    BlacklistFlag(String paramName, String column, boolean block) {
        this.paramName = paramName;
        this.column = column;
        this.block = block;
    }

    public String paramName() {
        return paramName;
    }

    public String column() {
        return column;
    }

    public boolean isBlock() {
        return block;
    }

    public static BlacklistFlag fromParamName(String paramName) {
        for (BlacklistFlag flag : values()) {
            if (flag.paramName.equals(paramName)) {
                return flag;
            }
        }
        return null;
    }
}
