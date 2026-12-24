/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.accounting;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.feign.services.AdvancedGlAccountEnquiryApi;
import org.apache.fineract.client.feign.services.GlAccountLedgerApi;
import org.apache.fineract.client.models.GetGlAccountEnquiryResponse;
import org.apache.fineract.client.models.GetGlAccountLedgerResponse;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

public class GlAccountLedgerIntegrationTest extends FeignIntegrationTest {

    @Test
    void theLedgerShowsDebitsAsDebitsAndClosesOnTheEnquiryBalance() {
        final Long office = new FeignOfficeHelper(fineractClient()).createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        final FeignAccountHelper accounts = new FeignAccountHelper(fineractClient());
        final Long asset = accounts.createAssetAccount(Utils.uniqueRandomStringGenerator("LDG_A_", 6)).getAccountID().longValue();
        final Long liability = accounts.createLiabilityAccount(Utils.uniqueRandomStringGenerator("LDG_L_", 6)).getAccountID().longValue();
        post(office, LocalDate.of(2024, 1, 10), asset, liability, 100);
        post(office, LocalDate.of(2024, 2, 10), asset, liability, 40);
        post(office, LocalDate.of(2024, 2, 11), liability, asset, 15);

        final GetGlAccountLedgerResponse assetLedger = february(office, asset);
        assertSummary(assetLedger, 100, 40, 15, 125);
        assertThat(assetLedger.getEntries()).hasSize(2);
        assertThat(assetLedger.getEntries().getFirst().getCredit()).isEqualByComparingTo("15");
        assertThat(assetLedger.getEntries().getLast().getDebit()).isEqualByComparingTo("40");
        assertThat(assetLedger.getEntries().getLast().getRunningBalance()).isEqualByComparingTo("140");
        assertSummary(february(office, liability), 100, 15, 40, 125);

        // The entries are older than the balance snapshots, which the enquiry starts from, until the nightly update has
        // run.
        SchedulerJobHelper.executeAndAwaitJobByShortName("GLB_SNAP");
        assertSummary(february(office, asset), 100, 40, 15, 125);
        assertSummary(february(office, liability), 100, 15, 40, 125);
        assertThat(enquiryBalance(office, asset)).isEqualByComparingTo("125");
        assertThat(enquiryBalance(office, liability)).isEqualByComparingTo("125");
    }

    private static void assertSummary(final GetGlAccountLedgerResponse ledger, final int opening, final int debit, final int credit,
            final int closing) {
        assertThat(ledger.getSummary().getOpeningBalance()).isEqualByComparingTo(BigDecimal.valueOf(opening));
        assertThat(ledger.getSummary().getTotalDebit()).isEqualByComparingTo(BigDecimal.valueOf(debit));
        assertThat(ledger.getSummary().getTotalCredit()).isEqualByComparingTo(BigDecimal.valueOf(credit));
        assertThat(ledger.getSummary().getClosingBalance()).isEqualByComparingTo(BigDecimal.valueOf(closing));
    }

    private void post(final Long officeId, final LocalDate date, final Long debit, final Long credit, final int amount) {
        ok(() -> fineractClient().journalEntries().createGLJournalEntry("",
                new JournalEntryCommand().officeId(officeId).currencyCode("USD").locale("en").dateFormat("uuuu-MM-dd").transactionDate(date)
                        .debits(List.of(line(debit, amount))).credits(List.of(line(credit, amount)))));
    }

    private static SingleDebitOrCreditEntryCommand line(final Long accountId, final int amount) {
        return new SingleDebitOrCreditEntryCommand().glAccountId(accountId).amount(BigDecimal.valueOf(amount));
    }

    private GetGlAccountLedgerResponse february(final Long officeId, final Long accountId) {
        return ok(() -> fineractClient().create(GlAccountLedgerApi.class).retrieveLedger(accountId, "2024-02-01", "2024-02-29", officeId,
                "USD", null));
    }

    private BigDecimal enquiryBalance(final Long officeId, final Long accountId) {
        return ok(() -> fineractClient().create(AdvancedGlAccountEnquiryApi.class).enquire(null, null, officeId, null, "USD", null, null,
                null, "2024-02-29", null)).stream().filter(row -> accountId.equals(row.getGlAccountId()))
                .map(GetGlAccountEnquiryResponse::getBalance).findFirst().orElseThrow();
    }
}
