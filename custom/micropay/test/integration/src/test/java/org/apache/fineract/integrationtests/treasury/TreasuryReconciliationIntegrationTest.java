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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayCurrencyHelper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.TreasuryAccountsApi;
import org.apache.fineract.client.feign.services.TreasuryReconciliationApi;
import org.apache.fineract.client.feign.services.TreasuryReconciliationApi.RetrieveLinesQueryParams;
import org.apache.fineract.client.feign.services.TreasuryReconciliationApi.RetrieveUnmatchedQueryParams;
import org.apache.fineract.client.models.CommandProcessingResult;
import org.apache.fineract.client.models.DeleteTreasuryReconciliationMatchesMatchIdRequest;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostTreasuryStatementFormatsRequest;
import org.apache.fineract.client.models.PostTreasuryStatementsLinesLineIdRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.client.models.TreasuryAccountRequest;
import org.apache.fineract.client.models.TreasuryReconciliationData;
import org.apache.fineract.client.models.TreasuryStatementLineData;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignJournalEntryHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Treasury statement reconciliation (P1.3): a CSV statement is imported, matched against the GL automatically, a bank
 * charge is explained with an adjusting entry, and the account ends up reconciled.
 *
 * <p>
 * The JSON statement import ({@code POST /treasury/statements} with a base64 {@code content}) shares its path and verb
 * with the multipart upload, so it is absent from the API spec and the generated client. It is sent through
 * {@link FeignRawHttpHelper}, which authenticates as the default admin (as the old REST calls did) and throws a
 * RuntimeException carrying the status and response body when the server refuses the import.
 */
public class TreasuryReconciliationIntegrationTest extends FeignIntegrationTest {

    private static final String CURRENCY = "USD";
    private static final long HEAD_OFFICE = 1L;
    private static final DateTimeFormatter CSV_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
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
    void statementIsImportedMatchedExplainedAndReconciled() {
        final long bankGl = this.glAccounts.createAssetAccount("TRS_RECON_BANK").getAccountID();
        final long fundingGl = this.glAccounts.createAssetAccount("TRS_RECON_FUND").getAccountID();
        final long chargesGl = this.glAccounts.createExpenseAccount("TRS_RECON_CHARGES").getAccountID();
        final long account = createAccount(bankGl);
        final LocalDate today = Utils.getLocalDateOfTenant();
        final LocalDate yesterday = today.minusDays(1);
        postJournalEntry(bankGl, fundingGl, "1000", yesterday, "DEP-" + account);
        postJournalEntry(fundingGl, bankGl, "300", today, null);

        final String format = Utils.uniqueRandomStringGenerator("CSV_", 6);
        ok(() -> reconciliation().createFormat(new PostTreasuryStatementFormatsRequest().code(format).name("Test bank CSV")
                .formatType("CSV").delimiter(",").headerRows(1).dateFormat("dd/MM/yyyy").dateColumn("Date").descriptionColumn("Narrative")
                .referenceColumn("Ref").debitColumn("Debit").creditColumn("Credit").balanceColumn("Balance")));

        // bank view: +1000 deposit (our debit), -300 payment (our credit), -15 charge not yet in the GL
        final String csv = "Date,Narrative,Ref,Debit,Credit,Balance\n" + CSV_DATE.format(yesterday) + ",Deposit,DEP-" + account
                + ",,1000.00,1000.00\n" + CSV_DATE.format(today) + ",Payment,PAY-1,300.00,,700.00\n" + CSV_DATE.format(today)
                + ",Ledger fee,FEE-1,15.00,,685.00\n";
        final String imported = FeignRawHttpHelper.post("/treasury/statements",
                "{\"treasuryAccountId\": " + account + ", \"formatCode\": \"" + format + "\", \"fileName\": \"it.csv\", \"content\": \""
                        + Base64.getEncoder().encodeToString(csv.getBytes(StandardCharsets.UTF_8)) + "\"}");
        final long statement = JsonParser.parseString(imported).getAsJsonObject().get("resourceId").getAsLong();

        assertThatThrownBy(() -> FeignRawHttpHelper.post("/treasury/statements",
                "{\"treasuryAccountId\": " + account + ", \"formatCode\": \"" + format + "\", \"content\": \""
                        + Base64.getEncoder().encodeToString(csv.getBytes(StandardCharsets.UTF_8)) + "\"}"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("duplicate.file");

        final CommandProcessingResult automatch = ok(() -> reconciliation().actOnStatement(statement, "automatch"));
        assertThat(((Number) automatch.getChanges().get("matched")).intValue()).isEqualTo(2);
        assertThat(((Number) automatch.getChanges().get("stillUnmatched")).intValue()).isEqualTo(1);

        final List<TreasuryStatementLineData> unmatched = ok(
                () -> reconciliation().retrieveLines(statement, new RetrieveLinesQueryParams().matchStatus("UNMATCHED")));
        assertThat(unmatched).hasSize(1);
        final long feeLine = unmatched.getFirst().getId();
        assertThat(unmatched.getFirst().getAmount()).isEqualByComparingTo("-15");

        final PostTreasuryStatementsLinesLineIdRequest explanation = new PostTreasuryStatementsLinesLineIdRequest()
                .reasonCode("BANK_CHARGE").glAccountId(chargesGl).note("Monthly ledger fee");
        // the importer may not book an adjusting entry from its own statement
        assertThat(fail(() -> reconciliation().actOnLine(feeLine, "explain", explanation)).getResponseBody())
                .contains("importer.cannot.post.adjustment");
        final FineractFeignClient explainer = userWith("EXPLAIN_TREASURYSTATEMENTLINE");
        final CommandProcessingResult explained = ok(
                () -> explainer.create(TreasuryReconciliationApi.class).actOnLine(feeLine, "explain", explanation));

        assertThat(ok(() -> reconciliation().retrieveStatement(statement)).getStatus()).isEqualTo("RECONCILED");
        final TreasuryReconciliationData recon = ok(() -> reconciliation().retrieveAccountReconciliation(account));
        assertThat(recon.getLastReconciledDate()).isEqualTo(today);
        assertThat(recon.getDifference()).isEqualByComparingTo("0");
        assertThat(recon.getUnmatchedJournalEntries()).isZero();
        assertThat(ok(() -> accounts().retrievePosition(account)).getUnreconciledCount()).isZero();

        // undoing the explanation reverses the adjusting entry and reopens the statement
        final long matchId = ((Number) explained.getChanges().get("matchId")).longValue();
        ok(() -> reconciliation().unmatch(matchId, new DeleteTreasuryReconciliationMatchesMatchIdRequest().reason("Booked twice")));
        assertThat(ok(() -> reconciliation().retrieveStatement(statement)).getStatus()).isEqualTo("IMPORTED");
        assertThat(ok(() -> reconciliation().retrieveUnmatched(new RetrieveUnmatchedQueryParams().accountId(account))).getStatementLines())
                .hasSize(1);
        assertThat(ok(() -> accounts().retrievePosition(account)).getBalance()).isEqualByComparingTo("700");
    }

    @Test
    void statementThatDoesNotAddUpIsRefused() {
        final long account = createAccount(this.glAccounts.createAssetAccount("TRS_RECON_BAD").getAccountID());
        final String csv = "15/10/2026,Deposit,X,,100.00,100.00\n16/10/2026,Payment,Y,30.00,,80.00\n";
        final String format = Utils.uniqueRandomStringGenerator("CSV_", 6);
        reconciliation().createFormat(new PostTreasuryStatementFormatsRequest().code(format).name("No header").formatType("CSV")
                .dateFormat("dd/MM/yyyy").dateColumn("1").debitColumn("4").creditColumn("5").balanceColumn("6"));

        assertThatThrownBy(() -> FeignRawHttpHelper.post("/treasury/statements",
                "{\"treasuryAccountId\": " + account + ", \"formatCode\": \"" + format + "\", \"content\": \""
                        + Base64.getEncoder().encodeToString(csv.getBytes(StandardCharsets.UTF_8)) + "\"}"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("running.balance.mismatch").hasMessageContaining("Line 2");
    }

    private TreasuryReconciliationApi reconciliation() {
        return fineractClient().create(TreasuryReconciliationApi.class);
    }

    private TreasuryAccountsApi accounts() {
        return fineractClient().create(TreasuryAccountsApi.class);
    }

    private long createAccount(final long glAccountId) {
        final String code = Utils.uniqueRandomStringGenerator("TRS_", 8);
        return ok(() -> accounts().createAccount(new TreasuryAccountRequest().code(code).name("Recon " + code).accountType("BANK")
                .glAccountId(glAccountId).officeId(HEAD_OFFICE).currencyCode(CURRENCY))).getResourceId();
    }

    private void postJournalEntry(final long debitGl, final long creditGl, final String amount, final LocalDate date,
            final String reference) {
        final BigDecimal value = new BigDecimal(amount);
        final JournalEntryCommand command = new JournalEntryCommand().amount(value).officeId(HEAD_OFFICE).currencyCode(CURRENCY)
                .locale("en").dateFormat("uuuu-MM-dd").transactionDate(date)
                .addDebitsItem(new SingleDebitOrCreditEntryCommand().glAccountId(debitGl).amount(value))
                .addCreditsItem(new SingleDebitOrCreditEntryCommand().glAccountId(creditGl).amount(value));
        if (reference != null) {
            command.referenceNumber(reference);
        }
        this.journalEntries.createJournalEntry(command);
    }

    private FineractFeignClient userWith(final String... permissions) {
        final Long roleId = ok(() -> fineractClient().roles()
                .createRole(new PostRolesRequest().name(Utils.uniqueRandomStringGenerator("TRS_ROLE_", 8)).description("Treasury test")))
                .getResourceId();
        final PutRolesRoleIdPermissionsRequest grant = new PutRolesRoleIdPermissionsRequest();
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
}
