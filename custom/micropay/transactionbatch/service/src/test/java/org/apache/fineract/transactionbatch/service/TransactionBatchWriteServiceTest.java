/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.transactionbatch.service;

import static org.apache.fineract.transactionbatch.service.BatchWorld.CLEARING;
import static org.apache.fineract.transactionbatch.service.BatchWorld.DATES;
import static org.apache.fineract.transactionbatch.service.BatchWorld.EXPENSE;
import static org.apache.fineract.transactionbatch.service.BatchWorld.HEADER_GL;
import static org.apache.fineract.transactionbatch.service.BatchWorld.INCOME;
import static org.apache.fineract.transactionbatch.service.BatchWorld.KAMPALA;
import static org.apache.fineract.transactionbatch.service.BatchWorld.SAVINGS;
import static org.apache.fineract.transactionbatch.service.BatchWorld.SUSPENSE;
import static org.apache.fineract.transactionbatch.service.BatchWorld.TODAY;
import static org.apache.fineract.transactionbatch.service.BatchWorld.USER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.transactionbatch.domain.TransactionBatch;
import org.apache.fineract.transactionbatch.domain.TransactionBatchItem;
import org.apache.fineract.transactionbatch.domain.TransactionBatchPosting;
import org.apache.fineract.transactionbatch.domain.TransactionBatchPostingStatus;
import org.apache.fineract.transactionbatch.domain.TransactionBatchStatus;
import org.apache.fineract.transactionbatch.exception.TransactionBatchNotFoundException;
import org.apache.fineract.transactionbatch.exception.TransactionBatchRuleException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Batches and their lines from entry to approval, the repair of a failed line and the settings. */
class TransactionBatchWriteServiceTest {

    private static final long MAKER = 20L;
    private static final long COMMAND = 500L;

    private final BatchWorld world = new BatchWorld();

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    // ---- batch ----

    @Test
    void aNewBatchBelongsToTheUsersBranch() {
        this.world.userIn(KAMPALA);
        final TransactionBatch batch = this.world.oneOff(", \"effectiveDate\": \"2026-12-20\"");

        assertThat(batch.getOfficeId()).isEqualTo(KAMPALA);
        assertThat(batch.getCode()).isEqualTo("100" + batch.getId());
        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.INACTIVE);
        assertThat(batch.getCreatedBy()).isEqualTo(USER);
        assertThat(batch.getEffectiveDate()).isEqualTo("2026-12-20");
    }

    @Test
    void aRecurringBatchTurnedIntoAOneOffLosesItsSchedule() {
        final TransactionBatch batch = this.world.recurring(2, "WEEKS", "2026-12-20", "2027-12-20");
        assertThat(batch.getFrequencyNumber()).isEqualTo(2);

        this.world.writes
                .update(this.world.command(batch.getId(), null, "{\"description\": \"Once\", \"recurring\": false," + DATES + "}"));

        assertThat(batch.getDescription()).isEqualTo("Once");
        assertThat(batch.getFrequencyNumber()).isNull();
        assertThat(batch.getFrequencyUnit()).isNull();
        assertThat(batch.getNextPostingDate()).isNull();
        assertThat(batch.getExpiryDate()).isNull();
    }

    @Test
    void deletingABatchTakesItsLinesAndFreesItsCopies() {
        final TransactionBatch batch = balanced();

        this.world.writes.delete(this.world.command(batch.getId(), null, "{}"));

        assertThat(this.world.batches).isEmpty();
        assertThat(this.world.items).isEmpty();
        verify(this.world.batchRepository).forgetCopiedFrom(batch.getId());
    }

    @Test
    void aCopyStartsInactiveWithNewReferences() {
        final TransactionBatch batch = this.world.active(balanced());

        final TransactionBatch copy = this.world.batches
                .get(this.world.writes.copy(this.world.command(batch.getId(), null, "{}")).getResourceId());

        assertThat(copy.status()).isEqualTo(TransactionBatchStatus.INACTIVE);
        assertThat(copy.getCopiedFromBatchId()).isEqualTo(batch.getId());
        assertThat(copy.getSubmittedBy()).isNull();
        assertThat(this.world.itemsOf(copy)).extracting(TransactionBatchItem::getReference).containsExactly(copy.getCode() + "2612150001",
                copy.getCode() + "2612150002");
        assertThat(this.world.itemsOf(copy)).extracting(TransactionBatchItem::getAmount).containsExactly(BatchWorld.money("10"),
                BatchWorld.money("10"));
    }

    @Test
    void anotherBranchsBatchIsOutOfReach() {
        final TransactionBatch batch = balanced();
        this.world.userIn(KAMPALA);

        assertThatThrownBy(() -> this.world.access.requireBatch(batch.getId())).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.world.access.requireBatchForUpdate(batch.getId())).isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.world.access.requireBatch(1L)).isInstanceOf(TransactionBatchNotFoundException.class);
        assertThatThrownBy(() -> this.world.access.requireBatchForUpdate(1L)).isInstanceOf(TransactionBatchNotFoundException.class);
    }

    @Test
    void onlyAnInactiveBatchThatIsNotSubmittedCanBeChanged() {
        final TransactionBatch batch = balanced();
        final Long line = this.world.itemsOf(batch).get(0).getId();
        this.world.pendingCommand = COMMAND;
        rule("pending.submit", () -> this.world.writes.delete(this.world.command(batch.getId(), null, "{}")));
        this.world.pendingCommand = null;
        this.world.active(batch);
        rule("not.inactive", () -> this.world.writes.deleteItem(this.world.command(line, batch.getId(), "{}")));
    }

    // ---- lines ----

    @Test
    void aLineTakesItsDefaultsFromTheBatch() {
        final TransactionBatch batch = this.world.oneOff();
        final String body = "{\"accountType\": \"GL\", \"glAccountId\": " + EXPENSE + ", \"officeId\": " + BatchWorld.HEAD_OFFICE
                + ", \"side\": \"DEBIT\", \"currencyCode\": \"USD\", \"amount\": 5, " + DATES + "}";
        final TransactionBatchItem line = this.world.items
                .get(this.world.writes.addItem(this.world.command(batch.getId(), null, body)).getResourceId());

        assertThat(line.getNarrative()).isEqualTo("Salaries");
        assertThat(line.getValueDate()).isEqualTo(TODAY);
        assertThat(line.getOfficeId()).as("the batch's own branch is not stored").isNull();
        assertThat(line.getReference()).isEqualTo(batch.getCode() + "2612150001");
    }

    @Test
    void aLineCanMoveFromAGlAccountToACustomer() {
        final TransactionBatch batch = balanced();
        final TransactionBatchItem line = this.world.itemsOf(batch).get(0);
        final String reference = line.getReference();

        this.world.writes.updateItem(this.world.command(line.getId(), batch.getId(),
                BatchWorld.item("\"accountType\": \"CUSTOMER\", \"savingsAccountId\": " + SAVINGS, "CREDIT", "3", TODAY)));

        assertThat(line.getGlAccountId()).isNull();
        assertThat(line.getSavingsAccountId()).isEqualTo(SAVINGS);
        assertThat(line.isDebit()).isFalse();
        assertThat(line.getReference()).isEqualTo(reference);
    }

    @Test
    void aReferenceIsUsedOnceInABatch() {
        final TransactionBatch batch = balanced();
        final TransactionBatchItem first = this.world.itemsOf(batch).get(0);
        final TransactionBatchItem second = this.world.itemsOf(batch).get(1);
        final String body = BatchWorld.item(
                "\"reference\": \"" + first.getReference() + "\", \"accountType\": \"GL\", \"glAccountId\": " + EXPENSE, "DEBIT", "3",
                TODAY);

        this.world.writes.updateItem(this.world.command(first.getId(), batch.getId(), body));
        assertThatThrownBy(() -> this.world.writes.updateItem(this.world.command(second.getId(), batch.getId(), body)))
                .isInstanceOf(PlatformApiDataValidationException.class);
        assertThatThrownBy(() -> this.world.writes.addItem(this.world.command(batch.getId(), null, body)))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void aLineIsRefusedForWhatIsWrongWithIt() {
        final TransactionBatch batch = this.world.oneOff(", \"effectiveDate\": \"2026-12-15\"");
        final String gl = "\"accountType\": \"GL\", \"glAccountId\": " + EXPENSE;

        rule("account.type.invalid", () -> this.world.add(batch, "\"accountType\": \"LOAN\"", "DEBIT", "1", TODAY));
        rule("side.invalid", () -> this.world.add(batch, gl, "BOTH", "1", TODAY));
        rule("value.date.after.effective", () -> this.world.add(batch, gl, "DEBIT", "1", TODAY.plusDays(1)));
        rule("gl.not.postable", () -> this.world.gl(batch, HEADER_GL, "DEBIT", "1", TODAY));
        rule("gl.required", () -> this.world.add(batch, "\"accountType\": \"GL\"", "DEBIT", "1", TODAY));
        rule("amount.invalid", () -> this.world.gl(batch, EXPENSE, "DEBIT", "10000000000000", TODAY));
        rule("amount.invalid", () -> this.world.gl(batch, EXPENSE, "DEBIT", "0.0000001", TODAY));
        assertThat(this.world.gl(batch, EXPENSE, "DEBIT", "9999999999999.999999", TODAY).getAmount()).isNotNull();
        batch.setDescription(null);
        rule("narrative.required", () -> this.world.gl(batch, EXPENSE, "DEBIT", "1", TODAY));
    }

    @Test
    void aLineIsDeletedOnlyFromItsOwnBatch() {
        final TransactionBatch batch = balanced();
        final TransactionBatch other = this.world.oneOff();
        final Long line = this.world.itemsOf(batch).get(0).getId();

        assertThatThrownBy(() -> this.world.writes.deleteItem(this.world.command(line, other.getId(), "{}")))
                .isInstanceOf(TransactionBatchNotFoundException.class);
        this.world.writes.deleteItem(this.world.command(line, batch.getId(), "{}"));
        assertThat(this.world.items).doesNotContainKey(line);
    }

    // ---- submit, approve, reject ----

    @Test
    void withoutMakerCheckerSubmittingActivatesTheBatch() {
        final TransactionBatch batch = this.world.active(balanced());

        assertThat(batch.isActiveStatus()).isTrue();
        assertThat(batch.getSubmittedBy()).isEqualTo(USER);
        assertThat(batch.getDecidedBy()).isEqualTo(USER);
        assertThat(batch.getDecidedOn()).isEqualTo(TODAY);
    }

    @Test
    void withMakerCheckerSubmittingWaitsExceptForACheckerSuperUser() {
        when(this.world.configuration.isMakerCheckerEnabledForTask("SUBMIT_TRANSACTIONBATCH")).thenReturn(true);
        assertThat(this.world.active(balanced()).isInactive()).isTrue();
        when(this.world.user.isCheckerSuperUser()).thenReturn(true);
        assertThat(this.world.active(balanced()).isActiveStatus()).isTrue();
    }

    @Test
    void approvingTheHeldSubmitActivatesTheBatch() {
        final TransactionBatch batch = balanced();
        hold(MAKER);

        this.world.submits.submit(this.world.held(COMMAND, batch.getId()));

        assertThat(batch.isActiveStatus()).isTrue();
        assertThat(batch.getSubmittedBy()).isEqualTo(MAKER);
        assertThat(batch.getDecidedBy()).isEqualTo(USER);
    }

    @Test
    void approvalIsRefusedToTheMakerAndForAnythingButTheHeldSubmit() {
        final TransactionBatch batch = balanced();
        hold(USER);
        rule("maker.is.approver", () -> this.world.submits.submit(this.world.held(COMMAND, batch.getId())));
        rule("pending.submit", () -> this.world.submits.submit(this.world.held(COMMAND + 1, batch.getId())));
        this.world.pendingCommand = null;
        rule("command.missing", () -> this.world.submits.submit(this.world.held(COMMAND + 1, batch.getId())));
        batch.setStatus(TransactionBatchStatus.REJECTED.getValue());
        rule("not.inactive", () -> this.world.submits.submit(this.world.held(COMMAND, batch.getId())));
    }

    @Test
    void aBatchMustHaveLinesThatBalanceAndCanPost() {
        final TransactionBatch batch = this.world.oneOff();
        rule("empty", () -> this.world.active(batch));
        this.world.gl(batch, EXPENSE, "DEBIT", "10", TODAY);
        rule("unbalanced", () -> this.world.active(batch));
        this.world.customer(batch, "CREDIT", "10", TODAY);
        this.world.currencySettings.clear();
        rule("setting.missing", () -> this.world.active(batch));
        assertThat(batch.isInactive()).isTrue();
    }

    @Test
    void rejectingRecordsWhoSubmittedAndWhoDecided() {
        final TransactionBatch batch = balanced();
        final CommandSource submit = hold(MAKER);
        when(submit.getEntityName()).thenReturn("TRANSACTIONBATCH");
        when(submit.getActionName()).thenReturn("SUBMIT");
        final AppUser checker = this.world.user;
        when(submit.getChecker()).thenReturn(checker);

        this.world.rejections.cleanup(submit);
        assertThat(batch.isInactive()).as("no batch named").isTrue();
        when(submit.getResourceId()).thenReturn(batch.getId());
        this.world.rejections.cleanup(submit);

        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.REJECTED);
        assertThat(batch.getSubmittedBy()).isEqualTo(MAKER);
        assertThat(batch.getDecidedBy()).isEqualTo(USER);
        assertThat(batch.getDecidedOn()).isEqualTo(TODAY);
    }

    @Test
    void rejectingAnythingElseLeavesTheBatchAlone() {
        final TransactionBatch batch = this.world.active(balanced());
        final CommandSource other = mock(CommandSource.class);
        when(other.getEntityName()).thenReturn("CLIENT");
        this.world.rejections.cleanup(other);
        when(other.getEntityName()).thenReturn("TRANSACTIONBATCH");
        when(other.getActionName()).thenReturn("UPDATE");
        this.world.rejections.cleanup(other);
        when(other.getActionName()).thenReturn("SUBMIT");
        when(other.getResourceId()).thenReturn(batch.getId());
        this.world.rejections.cleanup(other);

        assertThat(batch.isActiveStatus()).isTrue();
    }

    // ---- repair ----

    @Test
    void repairingTheLastFailedLineCompletesTheBatch() {
        final TransactionBatch batch = suspended();
        final TransactionBatchItem line = this.world.itemsOf(batch).get(0);
        final TransactionBatchPosting posting = posting(line);

        repair(line, posting.getId(), "{}");

        assertThat(posting.getStatus()).isEqualTo(TransactionBatchPostingStatus.REPAIRED.getValue());
        assertThat(posting.getRepairedBy()).isEqualTo(USER);
        assertThat(posting.getRepairSavingsTransactionId()).isNotNull();
        assertThat(this.world.customerPostings)
                .containsExactly("DEBIT " + SUSPENSE + " 10 2026-12-15 TBR-" + batch.getId() + "-1-" + line.getId());
        assertThat(line.getLastError()).isNull();
        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.POSTED);
        rule("repair.status", () -> repair(line, posting.getId(), "{}"));
    }

    @Test
    void aGlLineCanBeRepairedOntoAnotherAccount() {
        final TransactionBatch batch = this.world.oneOff();
        final TransactionBatchItem debit = this.world.gl(batch, EXPENSE, "DEBIT", "10", TODAY);
        this.world.gl(batch, INCOME, "CREDIT", "10", TODAY);
        this.world.active(batch);
        this.world.closedGl.add(EXPENSE);
        this.world.poster.postDueBatches();
        assertThat(batch.isPartiallyPosted()).isTrue();

        assertThatThrownBy(() -> repair(debit, posting(debit).getId(), "{\"glAccountId\": " + HEADER_GL + "}"))
                .isInstanceOf(TransactionBatchRuleException.class);
        repair(debit, posting(debit).getId(), "{\"glAccountId\": " + INCOME + "}");

        assertThat(debit.getGlAccountId()).isEqualTo(INCOME);
        assertThat(this.world.books()).as("income debited and credited, suspense and clearing back at 0").isEmpty();
        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.POSTED);
    }

    @Test
    void aRepairIsRefusedWhenItDoesNotFit() {
        final TransactionBatch batch = suspended();
        final TransactionBatchItem line = this.world.itemsOf(batch).get(0);
        final TransactionBatchPosting posted = posting(this.world.itemsOf(batch).get(1));
        final Long posting = posting(line).getId();

        assertThatThrownBy(() -> this.world.repairs.repair(this.world.command(1L, posting, "{}")))
                .isInstanceOf(TransactionBatchNotFoundException.class);
        assertThatThrownBy(() -> repair(line, posted.getId(), "{}")).isInstanceOf(TransactionBatchNotFoundException.class);
        rule("repair.not.suspended", () -> repair(this.world.itemsOf(batch).get(1), posted.getId(), "{}"));
        rule("repair.gl.customer", () -> repair(line, posting, "{\"glAccountId\": " + EXPENSE + "}"));
        this.world.currencySettings.clear();
        rule("setting.missing", () -> repair(line, posting, "{}"));
        this.world.userIn(KAMPALA);
        assertThatThrownBy(() -> repair(line, posting, "{}")).isInstanceOf(NoAuthorizationException.class);
    }

    // ---- settings ----

    @Test
    void settingsReplaceTheCurrenciesOfBefore() {
        this.world.config = null;
        this.world.settings.update(this.world.command(null, null, "{\"codePrefix\": \"B\", \"importRowCap\": 9, \"currencies\": "
                + "[{\"currencyCode\": \"UGX\", \"clearingGlAccountId\": " + CLEARING + ", \"suspenseGlAccountId\": " + SUSPENSE + "}]}"));

        assertThat(this.world.config.getCodePrefix()).isEqualTo("B");
        assertThat(this.world.config.getImportRowCap()).isEqualTo(9);
        assertThat(this.world.config.getLastModifiedBy()).isEqualTo(USER);
        assertThat(this.world.currencySettings).containsOnlyKeys("UGX");
    }

    private TransactionBatch balanced() {
        final TransactionBatch batch = this.world.oneOff();
        this.world.gl(batch, EXPENSE, "DEBIT", "10", TODAY);
        this.world.gl(batch, INCOME, "CREDIT", "10", TODAY);
        return batch;
    }

    /** A customer debit in suspense next to a posted GL credit. */
    private TransactionBatch suspended() {
        final TransactionBatch batch = this.world.oneOff();
        this.world.customer(batch, "DEBIT", "10", TODAY);
        this.world.gl(batch, INCOME, "CREDIT", "10", TODAY);
        this.world.active(batch);
        this.world.customerFailure = new IllegalStateException("No funds");
        this.world.poster.postDueBatches();
        this.world.customerFailure = null;
        assertThat(batch.isPartiallyPosted()).isTrue();
        return batch;
    }

    private TransactionBatchPosting posting(final TransactionBatchItem line) {
        return this.world.postings.values().stream().filter(p -> p.getItemId().equals(line.getId())).findFirst().orElseThrow();
    }

    private void repair(final TransactionBatchItem line, final Long posting, final String body) {
        this.world.repairs.repair(this.world.command(line.getId(), posting, body));
    }

    private CommandSource hold(final long makerId) {
        final AppUser maker = mock(AppUser.class);
        when(maker.getId()).thenReturn(makerId);
        final CommandSource held = mock(CommandSource.class);
        when(held.getMaker()).thenReturn(maker);
        when(this.world.commandSources.findById(COMMAND)).thenReturn(Optional.of(held));
        this.world.pendingCommand = COMMAND;
        return held;
    }

    private static void rule(final String code, final ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(TransactionBatchRuleException.class,
                ex -> assertThat(ex.getGlobalisationMessageCode()).isEqualTo("error.msg.transactionbatch." + code));
    }
}
