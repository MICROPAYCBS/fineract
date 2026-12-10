/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.treasury;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;

import com.micropay.fineract.integrationtests.MicropayCurrencyHelper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.feign.services.TreasuryAccountsApi;
import org.apache.fineract.client.feign.services.TreasuryAccountsApi.RetrieveAccountsQueryParams;
import org.apache.fineract.client.feign.services.TreasuryAccountsApi.RetrievePositionsQueryParams;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.client.models.TreasuryAccountData;
import org.apache.fineract.client.models.TreasuryAccountRequest;
import org.apache.fineract.client.models.TreasuryPositionData;
import org.apache.fineract.client.models.TreasuryPositionSummaryData;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignJournalEntryHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Treasury accounts and positions (P1.1): an account on an asset GL account shows the GL balance of its office and
 * currency, with its level status, and the day-end snapshot job records it.
 */
public class TreasuryAccountPositionIntegrationTest extends FeignIntegrationTest {

    private static final String CURRENCY = "USD";
    private static final long HEAD_OFFICE = 1L;

    private FeignAccountHelper glAccounts;
    private FeignJournalEntryHelper journalEntries;

    @BeforeEach
    void setup() {
        MicropayCurrencyHelper.ensureSelected(CURRENCY);
        this.glAccounts = new FeignAccountHelper(fineractClient());
        this.journalEntries = new FeignJournalEntryHelper(fineractClient());
    }

    @Test
    void positionFollowsTheGlAndFlagsLevels() {
        final long treasuryGl = this.glAccounts.createAssetAccount("TRS_BANK").getAccountID();
        final long contraGl = this.glAccounts.createAssetAccount("TRS_CONTRA").getAccountID();
        final long accountId = createAccount(treasuryGl, "100", "1000");

        TreasuryPositionData position = position(accountId);
        assertThat(position.getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(position.getLevelStatus()).isEqualTo("BELOW_MIN");

        postJournalEntry(treasuryGl, contraGl, "250", Utils.getLocalDateOfTenant());
        position = position(accountId);
        assertThat(position.getBalance()).isEqualByComparingTo("250");
        assertThat(position.getLevelStatus()).isEqualTo("OK");

        postJournalEntry(treasuryGl, contraGl, "900", Utils.getLocalDateOfTenant());
        position = position(accountId);
        assertThat(position.getBalance()).isEqualByComparingTo("1150");
        assertThat(position.getLevelStatus()).isEqualTo("ABOVE_MAX");

        final List<TreasuryPositionSummaryData> positions = ok(
                () -> accounts().retrievePositions(new RetrievePositionsQueryParams().officeId(HEAD_OFFICE).currency(CURRENCY)));
        Assertions.assertThat(positions.get(0).getAccounts()).anySatisfy(account -> {
            assertThat(account.getTreasuryAccountId()).isEqualTo(accountId);
            assertThat(account.getLevelStatus()).isEqualTo("ABOVE_MAX");
        });
        assertThat(positions.get(0).getAccountsAboveMax()).isPositive();
    }

    @Test
    void snapshotJobRecordsTheClosedDay() {
        final long treasuryGl = this.glAccounts.createAssetAccount("TRS_VAULT").getAccountID();
        final long contraGl = this.glAccounts.createAssetAccount("TRS_CONTRA").getAccountID();
        final long accountId = createAccount(treasuryGl, null, "50");
        final LocalDate closedDay = Utils.getLocalDateOfTenant().minusDays(1);
        postJournalEntry(treasuryGl, contraGl, "75", closedDay);
        postJournalEntry(treasuryGl, contraGl, "5", Utils.getLocalDateOfTenant());

        SchedulerJobHelper.executeAndAwaitJobByShortName("TRS_SNAP");
        // a second run for the same day overwrites rather than duplicates
        SchedulerJobHelper.executeAndAwaitJobByShortName("TRS_SNAP");

        final TreasuryPositionData position = position(accountId);
        assertThat(position.getLastSnapshotDate()).isNotNull();
        assertThat(position.getLastSnapshotBalance()).isEqualByComparingTo("75");
        assertThat(position.getLastSnapshotLevelStatus()).isEqualTo("ABOVE_MAX");
        assertThat(position.getBalance()).isEqualByComparingTo("80");
    }

    @Test
    void accountMustUseAnAssetDetailGlAccount() {
        final long incomeGl = this.glAccounts.createIncomeAccount("TRS_INCOME").getAccountID();

        final CallFailedRuntimeException failure = fail(() -> accounts().createAccount(accountRequest(incomeGl, null, null)));

        assertThat(failure.getStatus()).isEqualTo(403);
        assertThat(failure.getResponseBody()).contains("error.msg.treasury.account.gl.account.not.asset.detail");
    }

    @Test
    void minimumAboveMaximumIsRejected() {
        final long treasuryGl = this.glAccounts.createAssetAccount("TRS_RANGE").getAccountID();

        final CallFailedRuntimeException failure = fail(() -> accounts().createAccount(accountRequest(treasuryGl, "500", "100")));

        assertThat(failure.getStatus()).isEqualTo(400);
        assertThat(failure.getResponseBody()).contains("minBalance");
    }

    @Test
    void closedAccountLeavesTheListAndCannotBeChanged() {
        final long treasuryGl = this.glAccounts.createAssetAccount("TRS_CLOSE").getAccountID();
        final long accountId = createAccount(treasuryGl, null, null);

        ok(() -> accounts().updateAccount(accountId, new TreasuryAccountRequest().name("Renamed").maxBalance(new BigDecimal("999"))));
        assertThat(ok(() -> accounts().retrieveAccount(accountId)).getName()).isEqualTo("Renamed");

        ok(() -> accounts().actOnAccount(accountId, "close"));
        assertThat(ok(() -> accounts().retrieveAccount(accountId)).getStatus()).isEqualTo("CLOSED");

        final List<Long> activeIds = ok(
                () -> accounts().retrieveAccounts(new RetrieveAccountsQueryParams().status("ACTIVE").officeId(HEAD_OFFICE))).stream()
                .map(TreasuryAccountData::getId).toList();
        Assertions.assertThat(activeIds).doesNotContain(accountId);
        final CallFailedRuntimeException again = fail(
                () -> accounts().updateAccount(accountId, new TreasuryAccountRequest().name("Again")));
        assertThat(again.getStatus()).isEqualTo(403);
    }

    private TreasuryAccountsApi accounts() {
        return fineractClient().create(TreasuryAccountsApi.class);
    }

    private TreasuryPositionData position(final long accountId) {
        return ok(() -> accounts().retrievePosition(accountId));
    }

    private long createAccount(final long glAccountId, final String minBalance, final String maxBalance) {
        return ok(() -> accounts().createAccount(accountRequest(glAccountId, minBalance, maxBalance))).getResourceId();
    }

    private static TreasuryAccountRequest accountRequest(final long glAccountId, final String minBalance, final String maxBalance) {
        final String code = Utils.uniqueRandomStringGenerator("TRS_", 8);
        return new TreasuryAccountRequest().code(code).name("Treasury " + code).accountType("BANK").glAccountId(glAccountId)
                .officeId(HEAD_OFFICE).currencyCode(CURRENCY).counterpartyName("Test Bank")
                .minBalance(minBalance == null ? null : new BigDecimal(minBalance))
                .maxBalance(maxBalance == null ? null : new BigDecimal(maxBalance));
    }

    private void postJournalEntry(final long debitGl, final long creditGl, final String amount, final LocalDate date) {
        final BigDecimal value = new BigDecimal(amount);
        this.journalEntries.createJournalEntry(
                new JournalEntryCommand().amount(value).officeId(HEAD_OFFICE).currencyCode(CURRENCY).locale("en").dateFormat("uuuu-MM-dd")
                        .transactionDate(date).addDebitsItem(new SingleDebitOrCreditEntryCommand().glAccountId(debitGl).amount(value))
                        .addCreditsItem(new SingleDebitOrCreditEntryCommand().glAccountId(creditGl).amount(value)));
    }
}
