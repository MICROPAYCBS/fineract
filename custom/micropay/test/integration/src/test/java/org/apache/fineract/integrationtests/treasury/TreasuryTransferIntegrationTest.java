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
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.TreasuryAccountsApi;
import org.apache.fineract.client.feign.services.TreasuryTransfersApi;
import org.apache.fineract.client.feign.services.TreasuryTransfersApi.RetrieveInTransitQueryParams;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostTreasuryTransfersRequest;
import org.apache.fineract.client.models.PostTreasuryTransfersTransferIdRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.PutTreasurySettingsRequest;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.client.models.TreasuryAccountRequest;
import org.apache.fineract.client.models.TreasuryPositionData;
import org.apache.fineract.client.models.TreasuryTransferData;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignJournalEntryHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Treasury funding transfers (P1.2): request, approve, send and receive by three different users, with cash in transit
 * counted once and the GL moved at send and receive.
 */
public class TreasuryTransferIntegrationTest extends FeignIntegrationTest {

    private static final String CURRENCY = "USD";
    private static final long HEAD_OFFICE = 1L;
    private static final String PASSWORD = "A1b2c3d4e5f$";

    private FeignAccountHelper glAccounts;
    private FeignJournalEntryHelper journalEntries;

    @BeforeEach
    void setup() {
        MicropayCurrencyHelper.ensureSelected(CURRENCY);
        this.glAccounts = new FeignAccountHelper(fineractClient());
        this.journalEntries = new FeignJournalEntryHelper(fineractClient());
    }

    @Test
    void transferMovesThroughCashInTransit() {
        final long inTransitGl = this.glAccounts.createAssetAccount("TRS_TRANSIT").getAccountID();
        final long bankGl = this.glAccounts.createAssetAccount("TRS_BANK").getAccountID();
        final long vaultGl = this.glAccounts.createAssetAccount("TRS_VAULT").getAccountID();
        final long fundingGl = this.glAccounts.createAssetAccount("TRS_FUND").getAccountID();
        ok(() -> transfers()
                .updateTreasurySettings(new PutTreasurySettingsRequest().currencyCode(CURRENCY).cashInTransitGlAccountId(inTransitGl)));
        final long bank = createAccount(bankGl, "BANK");
        final long vault = createAccount(vaultGl, "VAULT");
        postJournalEntry(bankGl, fundingGl, "1000");

        final TreasuryTransfersApi approver = userWith("APPROVE_TREASURYTRANSFER", "READ_TREASURYTRANSFER")
                .create(TreasuryTransfersApi.class);
        final TreasuryTransfersApi sender = userWith("SEND_TREASURYTRANSFER", "READ_TREASURYTRANSFER").create(TreasuryTransfersApi.class);
        // the sender may not also receive (TreasurySegregation)
        final TreasuryTransfersApi receiver = userWith("RECEIVE_TREASURYTRANSFER", "READ_TREASURYTRANSFER")
                .create(TreasuryTransfersApi.class);

        final long transferId = ok(() -> transfers().createTransfer(
                new PostTreasuryTransfersRequest().fromAccountId(bank).toAccountId(vault).amount(new BigDecimal("400")).reference("IT-1")))
                .getResourceId();

        // the requester may not approve
        assertThat(fail(() -> transfers().actOnTransfer(transferId, "approve", new PostTreasuryTransfersTransferIdRequest()))
                .getResponseBody()).contains("same.user");
        ok(() -> approver.actOnTransfer(transferId, "approve", new PostTreasuryTransfersTransferIdRequest()));
        assertThat(position(bank).getPendingOut()).isEqualByComparingTo("400");
        assertThat(position(bank).getBalance()).isEqualByComparingTo("1000");

        // the approver may not send
        final CallFailedRuntimeException approverSend = fail(
                () -> approver.actOnTransfer(transferId, "send", new PostTreasuryTransfersTransferIdRequest()));
        assertThat(approverSend.getStatus()).isNotEqualTo(200);
        ok(() -> sender.actOnTransfer(transferId, "send", new PostTreasuryTransfersTransferIdRequest()));
        assertThat(position(bank).getBalance()).isEqualByComparingTo("600");
        assertThat(position(bank).getPendingOut()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(position(vault).getPendingIn()).isEqualByComparingTo("400");
        assertThat(position(vault).getProjectedBalance()).isEqualByComparingTo("400");
        final List<TreasuryTransferData> inTransit = ok(() -> transfers().retrieveInTransit(new RetrieveInTransitQueryParams()));
        Assertions.assertThat(inTransit).anySatisfy(row -> assertThat(row.getId()).isEqualTo(transferId));
        assertThat(
                fail(() -> transfers().actOnTransfer(transferId, "cancel", new PostTreasuryTransfersTransferIdRequest())).getResponseBody())
                .contains("cannot.cancel");

        ok(() -> receiver.actOnTransfer(transferId, "receive", new PostTreasuryTransfersTransferIdRequest()));
        assertThat(position(vault).getBalance()).isEqualByComparingTo("400");
        assertThat(position(vault).getPendingIn()).isEqualByComparingTo(BigDecimal.ZERO);

        final TreasuryTransferData transfer = ok(() -> transfers().retrieveTransfer(transferId));
        assertThat(transfer.getStatus()).isEqualTo("RECEIVED");
        assertThat(transfer.getSendTransactionId()).isEqualTo("TR-TFS-" + transferId);
        assertThat(transfer.getReceiveTransactionId()).isEqualTo("TR-TFR-" + transferId);
    }

    @Test
    void sendIsBlockedWithoutTheBalance() {
        final long inTransitGl = this.glAccounts.createAssetAccount("TRS_TRANSIT").getAccountID();
        transfers().updateTreasurySettings(new PutTreasurySettingsRequest().currencyCode(CURRENCY).cashInTransitGlAccountId(inTransitGl)
                .allowInsufficientBalance(false));
        final long bank = createAccount(this.glAccounts.createAssetAccount("TRS_EMPTY").getAccountID(), "BANK");
        final long vault = createAccount(this.glAccounts.createAssetAccount("TRS_VAULT").getAccountID(), "VAULT");
        final TreasuryTransfersApi approver = userWith("APPROVE_TREASURYTRANSFER").create(TreasuryTransfersApi.class);
        final TreasuryTransfersApi sender = userWith("SEND_TREASURYTRANSFER").create(TreasuryTransfersApi.class);

        final long transferId = ok(() -> transfers()
                .createTransfer(new PostTreasuryTransfersRequest().fromAccountId(bank).toAccountId(vault).amount(new BigDecimal("5"))))
                .getResourceId();
        approver.actOnTransfer(transferId, "approve", new PostTreasuryTransfersTransferIdRequest());

        assertThat(fail(() -> sender.actOnTransfer(transferId, "send", new PostTreasuryTransfersTransferIdRequest())).getResponseBody())
                .contains("insufficient.balance");
        ok(() -> transfers().actOnTransfer(transferId, "cancel", new PostTreasuryTransfersTransferIdRequest().note("No funds")));
        assertThat(ok(() -> transfers().retrieveTransfer(transferId)).getStatus()).isEqualTo("CANCELLED");
    }

    @Test
    void transferBetweenCurrenciesIsRejected() {
        final long ugx = createAccount(this.glAccounts.createAssetAccount("TRS_UGX").getAccountID(), "BANK", "UGX");
        final long usd = createAccount(this.glAccounts.createAssetAccount("TRS_USD").getAccountID(), "BANK", CURRENCY);

        assertThat(fail(() -> transfers()
                .createTransfer(new PostTreasuryTransfersRequest().fromAccountId(ugx).toAccountId(usd).amount(new BigDecimal("5"))))
                .getResponseBody()).contains("currency.mismatch");
    }

    private TreasuryTransfersApi transfers() {
        return fineractClient().create(TreasuryTransfersApi.class);
    }

    private TreasuryAccountsApi accounts() {
        return fineractClient().create(TreasuryAccountsApi.class);
    }

    private long createAccount(final long glAccountId, final String type) {
        return createAccount(glAccountId, type, CURRENCY);
    }

    private long createAccount(final long glAccountId, final String type, final String currency) {
        MicropayCurrencyHelper.ensureSelected(currency);
        final String code = Utils.uniqueRandomStringGenerator("TRS_", 8);
        return ok(() -> accounts().createAccount(new TreasuryAccountRequest().code(code).name("Treasury " + code).accountType(type)
                .glAccountId(glAccountId).officeId(HEAD_OFFICE).currencyCode(currency))).getResourceId();
    }

    private FineractFeignClient userWith(final String... permissions) {
        final Long roleId = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("TRS_ROLE_", 8)).description("Treasury test")))
                .getResourceId();
        final PutRolesRoleIdPermissionsRequest grant = new PutRolesRoleIdPermissionsRequest();
        grant.putPermissionsItem("READ_TREASURYACCOUNT", true);
        for (final String permission : permissions) {
            grant.putPermissionsItem(permission, true);
        }
        ok(() -> fineractClient().roles().updateRolePermissions(roleId, grant));
        final String username = Utils.uniqueRandomStringGenerator("trs_", 8);
        ok(() -> fineractClient().users()
                .createUser(new PostUsersRequest().username(username).password(PASSWORD).repeatPassword(PASSWORD).firstname("Treasury")
                        .lastname("Tester").email(username + "@test.example.org").officeId(HEAD_OFFICE).roles(List.of(roleId))
                        .sendPasswordToEmail(false)));
        return FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }

    private TreasuryPositionData position(final long accountId) {
        return ok(() -> accounts().retrievePosition(accountId));
    }

    private void postJournalEntry(final long debitGl, final long creditGl, final String amount) {
        final BigDecimal value = new BigDecimal(amount);
        this.journalEntries.createJournalEntry(new JournalEntryCommand().amount(value).officeId(HEAD_OFFICE).currencyCode(CURRENCY)
                .locale("en").dateFormat("uuuu-MM-dd").transactionDate(Utils.getLocalDateOfTenant())
                .addDebitsItem(new SingleDebitOrCreditEntryCommand().glAccountId(debitGl).amount(value))
                .addCreditsItem(new SingleDebitOrCreditEntryCommand().glAccountId(creditGl).amount(value)));
    }
}
