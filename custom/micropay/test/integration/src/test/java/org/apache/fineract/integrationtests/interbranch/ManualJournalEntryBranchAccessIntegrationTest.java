/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.interbranch;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.PostJournalEntriesTransactionIdRequest;
import org.apache.fineract.client.models.PostJournalEntriesTransactionIdResponse;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

public class ManualJournalEntryBranchAccessIntegrationTest extends FeignIntegrationTest {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final LocalDate OFFICE_OPENING_DATE = LocalDate.of(2007, 7, 1);

    @Test
    void aBranchAccountantPostsOnlyInTheOwnBranch() {
        final FeignOfficeHelper offices = new FeignOfficeHelper(fineractClient());
        final Long ownBranch = offices.createOffice(OFFICE_OPENING_DATE).getOfficeId();
        final Long otherBranch = offices.createOffice(OFFICE_OPENING_DATE).getOfficeId();
        final FeignAccountHelper accounts = new FeignAccountHelper(fineractClient());
        final Long debit = accounts.createAssetAccount(Utils.uniqueRandomStringGenerator("JE_A_", 6)).getAccountID().longValue();
        final Long credit = accounts.createLiabilityAccount(Utils.uniqueRandomStringGenerator("JE_L_", 6)).getAccountID().longValue();
        final FineractFeignClient accountant = createAccountant(ownBranch);

        assertThat(fail(() -> accountant.journalEntries().createGLJournalEntry("", entry(otherBranch, null, debit, credit))).getStatus())
                .isEqualTo(403);
        assertThat(
                fail(() -> accountant.journalEntries().createGLJournalEntry("", entry(ownBranch, otherBranch, debit, credit))).getStatus())
                .isEqualTo(403);

        assertThat(ok(() -> accountant.journalEntries().createGLJournalEntry("", entry(ownBranch, null, debit, credit))).getTransactionId())
                .isNotBlank();
        assertThat(ok(() -> fineractClient().journalEntries().createGLJournalEntry("", entry(otherBranch, null, debit, credit)))
                .getTransactionId()).isNotBlank();
    }

    @Test
    void aBranchAccountantChangesOnlyEntriesOfTheOwnBranch() {
        final FeignOfficeHelper offices = new FeignOfficeHelper(fineractClient());
        final Long ownBranch = offices.createOffice(OFFICE_OPENING_DATE).getOfficeId();
        final Long otherBranch = offices.createOffice(OFFICE_OPENING_DATE).getOfficeId();
        final FeignAccountHelper accounts = new FeignAccountHelper(fineractClient());
        final Long debit = accounts.createAssetAccount(Utils.uniqueRandomStringGenerator("JE_A_", 6)).getAccountID().longValue();
        final Long credit = accounts.createLiabilityAccount(Utils.uniqueRandomStringGenerator("JE_L_", 6)).getAccountID().longValue();
        final String own = post(entry(ownBranch, null, debit, credit));
        final String other = post(entry(otherBranch, null, debit, credit));
        final String both = post(entry(ownBranch, null, debit, credit).debits(List.of(line(debit, ownBranch), line(debit, otherBranch)))
                .credits(List.of(line(credit, ownBranch), line(credit, otherBranch))));
        final FineractFeignClient accountant = createAccountant(ownBranch);

        for (final String transactionId : List.of(other, both)) {
            assertThat(fail(() -> renarrate(accountant, transactionId)).getStatus()).isEqualTo(403);
            assertThat(fail(() -> reverse(accountant, transactionId)).getStatus()).isEqualTo(403);
        }
        ok(() -> renarrate(accountant, own));
        ok(() -> reverse(accountant, own));
        ok(() -> renarrate(fineractClient(), both));
        ok(() -> reverse(fineractClient(), both));
    }

    private String post(final JournalEntryCommand entry) {
        return ok(() -> fineractClient().journalEntries().createGLJournalEntry("", entry)).getTransactionId();
    }

    private static PostJournalEntriesTransactionIdResponse renarrate(final FineractFeignClient client, final String transactionId) {
        return client.journalEntries().createReversalJournalEntry(transactionId, "updateNarration",
                new PostJournalEntriesTransactionIdRequest().transactionComments("corrected"));
    }

    private static PostJournalEntriesTransactionIdResponse reverse(final FineractFeignClient client, final String transactionId) {
        return client.journalEntries().createReversalJournalEntry(transactionId, "reverse", new PostJournalEntriesTransactionIdRequest());
    }

    private static JournalEntryCommand entry(final Long officeId, final Long lineOfficeId, final Long debit, final Long credit) {
        return new JournalEntryCommand().officeId(officeId).currencyCode("USD").locale("en").dateFormat("uuuu-MM-dd")
                .transactionDate(LocalDate.of(2024, 1, 10)).debits(List.of(line(debit, lineOfficeId)))
                .credits(List.of(line(credit, lineOfficeId)));
    }

    private static SingleDebitOrCreditEntryCommand line(final Long accountId, final Long officeId) {
        return new SingleDebitOrCreditEntryCommand().glAccountId(accountId).officeId(officeId).amount(BigDecimal.TEN);
    }

    private FineractFeignClient createAccountant(final Long officeId) {
        final Long roleId = ok(() -> fineractClient().roles().createRole(
                new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("TEST_ROLE_", 10)).description("Journal entry test role")))
                .getResourceId();
        ok(() -> fineractClient().roles().updateRolePermissions(roleId,
                new PutRolesRoleIdPermissionsRequest().putPermissionsItem("CREATE_JOURNALENTRY", true)
                        .putPermissionsItem("UPDATE_JOURNALENTRY", true).putPermissionsItem("REVERSE_JOURNALENTRY", true)));
        final String username = Utils.uniqueRandomStringGenerator("accountant_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Branch")
                        .lastname("Accountant").email(username + "@test.example.org").officeId(officeId).roles(List.of(roleId))
                        .sendPasswordToEmail(false)));
        return FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }
}
