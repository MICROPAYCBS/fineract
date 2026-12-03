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

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.Set;
import lombok.Builder;
import lombok.Getter;

/**
 * A client blacklist entry as the API returns it. Dates are ISO strings. {@code inForce} says whether the entry applies
 * on the business date: not removed, started and not ended.
 */
@Getter
@Builder(toBuilder = true)
public class BlacklistEntryData {

    private final Long id;
    private final Long clientId;
    private final String clientName;
    private final String clientAccountNo;
    private final Long officeId;
    private final String officeName;
    private final String customerName;
    private final Long reasonId;
    private final String reasonName;
    private final Long categoryId;
    private final String categoryCode;
    private final String categoryDescription;
    private final Long riskId;
    private final String riskName;
    private final BlacklistSourceType sourceType;
    private final String reference;
    private final String dateBlacklisted;
    private final String startDate;
    private final String endDate;
    private final String reviewDate;
    private final BlacklistStatus status;
    private final boolean inForce;
    private final boolean reviewDue;

    private final boolean blockAccountOpening;
    private final boolean blockLoanApplication;
    private final boolean blockDeposits;
    private final boolean blockWithdrawals;
    private final boolean blockTransfers;
    private final boolean blockDigitalChannels;
    private final boolean blockCardIssuance;
    private final boolean sanctionsMatch;
    private final boolean pep;
    private final boolean fraud;
    private final boolean creditBureau;

    private final String comments;
    private final Long approvedById;
    private final String approvedByName;
    private final String approvalDate;
    private final String createdByUsername;
    private final String createdOn;
    private final String lastModifiedByUsername;
    private final String lastModifiedOn;

    /** Number of savings accounts whose debits or credits this entry is currently blocking. */
    private final Integer blockedAccounts;

    public boolean has(BlacklistFlag flag) {
        return switch (flag) {
            case BLOCK_ACCOUNT_OPENING -> blockAccountOpening;
            case BLOCK_LOAN_APPLICATION -> blockLoanApplication;
            case BLOCK_DEPOSITS -> blockDeposits;
            case BLOCK_WITHDRAWALS -> blockWithdrawals;
            case BLOCK_TRANSFERS -> blockTransfers;
            case BLOCK_DIGITAL_CHANNELS -> blockDigitalChannels;
            case BLOCK_CARD_ISSUANCE -> blockCardIssuance;
            case SANCTIONS_MATCH -> sanctionsMatch;
            case PEP -> pep;
            case FRAUD -> fraud;
            case CREDIT_BUREAU -> creditBureau;
        };
    }

    public Set<BlacklistFlag> flags() {
        final Set<BlacklistFlag> flags = EnumSet.noneOf(BlacklistFlag.class);
        for (BlacklistFlag flag : BlacklistFlag.values()) {
            if (has(flag)) {
                flags.add(flag);
            }
        }
        return flags;
    }

    /** Withdrawals and transfers both mean money leaving the customer's accounts. */
    public boolean blocksDebits() {
        return blockWithdrawals || blockTransfers;
    }

    public boolean blocksCredits() {
        return blockDeposits;
    }

    public LocalDate startLocalDate() {
        return startDate == null ? null : LocalDate.parse(startDate);
    }

    public LocalDate endLocalDate() {
        return endDate == null ? null : LocalDate.parse(endDate);
    }

    public LocalDate reviewLocalDate() {
        return reviewDate == null ? null : LocalDate.parse(reviewDate);
    }

    public static boolean isInForce(BlacklistStatus status, LocalDate startDate, LocalDate endDate, LocalDate today) {
        return status != null && status.isOpen() && startDate != null && !startDate.isAfter(today)
                && (endDate == null || !endDate.isBefore(today));
    }

    public static String iso(OffsetDateTime dateTime) {
        return dateTime == null ? null : dateTime.toString();
    }
}
