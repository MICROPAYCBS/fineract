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
import org.apache.fineract.client.models.GetGlAccountEnquiryResponse;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.common.SchedulerJobHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

public class GlBalanceSnapshotIntegrationTest extends FeignIntegrationTest {

    private static final String BACKFILL = "GLB_BBFL";
    private static final String NIGHTLY_UPDATE = "GLB_SNAP";
    /** Reads the sealed month-end snapshot of January 2024. */
    private static final String MONTH_AFTER_ENTRY = "2024-02-10";

    @Test
    void theBackfillAndTheNightlyUpdateBothPickUpEntriesPostedWithAnEarlierDate() {
        final Long office = new FeignOfficeHelper(fineractClient()).createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        final FeignAccountHelper accounts = new FeignAccountHelper(fineractClient());
        final Long debit = accounts.createAssetAccount(Utils.uniqueRandomStringGenerator("GLB_A_", 6)).getAccountID().longValue();
        final Long credit = accounts.createLiabilityAccount(Utils.uniqueRandomStringGenerator("GLB_L_", 6)).getAccountID().longValue();

        post(office, debit, credit);
        SchedulerJobHelper.executeAndAwaitJobByShortName(BACKFILL);
        assertThat(balance(office, debit)).isEqualByComparingTo("10");

        post(office, debit, credit);
        SchedulerJobHelper.executeAndAwaitJobByShortName(BACKFILL);
        assertThat(balance(office, debit)).isEqualByComparingTo("20");

        post(office, debit, credit);
        SchedulerJobHelper.executeAndAwaitJobByShortName(NIGHTLY_UPDATE);
        assertThat(balance(office, debit)).isEqualByComparingTo("30");
        assertThat(balance(office, debit, MONTH_AFTER_ENTRY)).isEqualByComparingTo("30");
    }

    private void post(final Long officeId, final Long debit, final Long credit) {
        ok(() -> fineractClient().journalEntries().createGLJournalEntry("",
                new JournalEntryCommand().officeId(officeId).currencyCode("USD").locale("en").dateFormat("uuuu-MM-dd")
                        .transactionDate(LocalDate.of(2024, 1, 10)).debits(List.of(line(debit))).credits(List.of(line(credit)))));
    }

    private static SingleDebitOrCreditEntryCommand line(final Long accountId) {
        return new SingleDebitOrCreditEntryCommand().glAccountId(accountId).amount(BigDecimal.TEN);
    }

    private BigDecimal balance(final Long officeId, final Long accountId) {
        return balance(officeId, accountId, null);
    }

    private BigDecimal balance(final Long officeId, final Long accountId, final String asOfDate) {
        return ok(() -> fineractClient().create(AdvancedGlAccountEnquiryApi.class).enquire(null, null, officeId, null, "USD", null, null,
                null, null, null)).stream().filter(row -> accountId.equals(row.getGlAccountId()))
                .map(GetGlAccountEnquiryResponse::getBalance).findFirst().orElseThrow();
    }
}
