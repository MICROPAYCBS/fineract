/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
