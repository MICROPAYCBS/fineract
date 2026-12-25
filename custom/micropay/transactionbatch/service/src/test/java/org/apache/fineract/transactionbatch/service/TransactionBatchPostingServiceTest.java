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
import static org.apache.fineract.transactionbatch.service.BatchWorld.EXPENSE;
import static org.apache.fineract.transactionbatch.service.BatchWorld.INCOME;
import static org.apache.fineract.transactionbatch.service.BatchWorld.JINJA;
import static org.apache.fineract.transactionbatch.service.BatchWorld.KAMPALA;
import static org.apache.fineract.transactionbatch.service.BatchWorld.SUSPENSE;
import static org.apache.fineract.transactionbatch.service.BatchWorld.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.transactionbatch.domain.TransactionBatch;
import org.apache.fineract.transactionbatch.domain.TransactionBatchItem;
import org.apache.fineract.transactionbatch.domain.TransactionBatchItemStatus;
import org.apache.fineract.transactionbatch.domain.TransactionBatchPosting;
import org.apache.fineract.transactionbatch.domain.TransactionBatchRun;
import org.apache.fineract.transactionbatch.domain.TransactionBatchStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TransactionBatchPostingServiceTest {

    private static final LocalDate TOMORROW = TODAY.plusDays(1);

    private final BatchWorld world = new BatchWorld();

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void postsEveryLineOfAOneOffBatchOnce() {
        final TransactionBatch batch = this.world.oneOff();
        final TransactionBatchItem debit = this.world.gl(batch, EXPENSE, "DEBIT", "100", TODAY.minusDays(2));
        final TransactionBatchItem credit = this.world.customer(batch, "CREDIT", "100", TODAY.minusDays(2));
        this.world.active(batch);

        this.world.poster.postDueBatches();
        this.world.poster.postDueBatches();

        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.POSTED);
        assertThat(batch.getPostedOn()).isEqualTo(TODAY);
        assertThat(this.world.books()).isEqualTo(Map.of("1/" + EXPENSE, 100, "1/" + CLEARING, -100));
        assertThat(this.world.entries).allSatisfy(e -> assertThat(e.getTransactionDate()).isEqualTo(TODAY.minusDays(2)));
        assertThat(this.world.customerPostings)
                .containsExactly("CREDIT " + CLEARING + " 100 2026-12-13 TB-" + batch.getId() + "-1-" + credit.getId());
        assertThat(debit.getStatus()).isEqualTo(TransactionBatchItemStatus.POSTED.getValue());
        final TransactionBatchRun run = this.world.runs.values().iterator().next();
        assertThat(run.isCompleted()).isTrue();
        assertThat(run.getPostedCount()).isEqualTo(2);
        assertThat(run.getSuspendedCount()).isZero();
    }

    @Test
    void aLineDatedTomorrowWaitsAndTodaysLinesAreNotPostedAgain() {
        final TransactionBatch batch = this.world.oneOff();
        balanced(batch, "10", TODAY);
        balanced(batch, "7", TOMORROW);
        this.world.active(batch);

        this.world.poster.postDueBatches();
        assertThat(batch.isActiveStatus()).isTrue();
        assertThat(this.world.books()).isEqualTo(Map.of("1/" + EXPENSE, 10, "1/" + INCOME, -10));

        BatchWorld.today(TOMORROW);
        this.world.poster.postDueBatches();
        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.POSTED);
        assertThat(this.world.books()).isEqualTo(Map.of("1/" + EXPENSE, 17, "1/" + INCOME, -17));
        assertThat(this.world.runs).hasSize(1);
    }

    @Test
    void aRunInterruptedYesterdayIsCarriedOnToday() {
        final TransactionBatch batch = this.world.oneOff();
        balanced(batch, "10", TODAY);
        this.world.active(batch);
        // neither the income line nor its suspense entry can be booked
        this.world.closedGl.add(INCOME);
        this.world.closedGl.add(SUSPENSE);
        this.world.poster.postDueBatches();
        assertThat(batch.isActiveStatus()).isTrue();

        this.world.closedGl.clear();
        BatchWorld.today(TOMORROW);
        this.world.poster.postDueBatches();

        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.POSTED);
        assertThat(this.world.entries.stream().filter(e -> e.getGlAccount().getId() == EXPENSE)).hasSize(1);
        assertThat(this.world.runs).hasSize(1);
    }

    @Test
    void aFailedLineGoesToSuspenseAndTheOthersPost() {
        final TransactionBatch batch = this.world.oneOff();
        final TransactionBatchItem debit = this.world.customer(batch, "DEBIT", "40", TODAY);
        final TransactionBatchItem credit = this.world.customer(batch, "CREDIT", "15", TODAY);
        this.world.gl(batch, INCOME, "CREDIT", "25", TODAY);
        this.world.active(batch);
        this.world.customerFailure = new IllegalStateException("x".repeat(1200));

        this.world.poster.postDueBatches();

        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.PARTIALLY_POSTED);
        assertThat(this.world.books()).isEqualTo(Map.of("1/" + SUSPENSE, 25, "1/" + INCOME, -25));
        assertThat(debit.getStatus()).isEqualTo(TransactionBatchItemStatus.SUSPENDED.getValue());
        assertThat(debit.getLastError()).hasSize(1000);
        assertThat(credit.getStatus()).isEqualTo(TransactionBatchItemStatus.SUSPENDED.getValue());
        final TransactionBatchPosting posting = this.world.postings.values().iterator().next();
        assertThat(posting.isSuspended()).isTrue();
        assertThat(posting.getSuspenseTransactionId()).isEqualTo("TBS-" + batch.getId() + "-1-" + debit.getId());
        assertThat(this.world.runs.values().iterator().next().getSuspendedCount()).isEqualTo(2);
    }

    @Test
    void aFailureWithoutAMessageIsNamed() {
        assertThat(TransactionBatchSuspensePoster.message(new IllegalStateException())).isEqualTo("IllegalStateException");
        assertThat(TransactionBatchSuspensePoster.message(new IllegalStateException(" "))).isEqualTo("IllegalStateException");
        assertThat(TransactionBatchSuspensePoster.message(new IllegalStateException("No funds"))).isEqualTo("No funds");
    }

    @Test
    void aBatchWaitsForItsEffectiveDate() {
        final TransactionBatch batch = this.world.oneOff(", \"effectiveDate\": \"2026-12-16\"");
        balanced(batch, "10", TODAY);
        this.world.active(batch);

        this.world.poster.postDueBatches();
        assertThat(this.world.entries).isEmpty();

        BatchWorld.today(TOMORROW);
        this.world.poster.postDueBatches();
        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.POSTED);
    }

    @Test
    void aClosedPeriodInAnyBranchOfTheBatchHoldsItBack() {
        final TransactionBatch batch = this.world.oneOff();
        this.world.add(batch, "\"accountType\": \"GL\", \"officeId\": " + KAMPALA + ", \"glAccountId\": " + EXPENSE, "DEBIT", "10", TODAY);
        this.world.customerIn(JINJA);
        this.world.customer(batch, "CREDIT", "10", TODAY);
        this.world.active(batch);

        for (final long closed : new long[] { BatchWorld.HEAD_OFFICE, KAMPALA, JINJA }) {
            this.world.closures.put(closed, TODAY);
            this.world.poster.postDueBatches();
            assertThat(this.world.postings).as("closed in " + closed).isEmpty();
            this.world.closures.clear();
        }
        this.world.poster.postDueBatches();
        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.POSTED);
        assertThat(this.world.books())
                .isEqualTo(Map.of("2/" + EXPENSE, 10, "2/" + BatchWorld.BRIDGE, -10, "1/" + BatchWorld.BRIDGE, 10, "1/" + CLEARING, -10));
    }

    @Test
    void closingThePeriodOfPostedLinesDoesNotHoldBackTheRest() {
        final TransactionBatch batch = this.world.oneOff();
        balanced(batch, "10", TODAY);
        balanced(batch, "7", TOMORROW);
        this.world.active(batch);
        this.world.poster.postDueBatches();

        this.world.closures.put(BatchWorld.HEAD_OFFICE, TODAY);
        BatchWorld.today(TOMORROW);
        this.world.poster.postDueBatches();

        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.POSTED);
    }

    @Test
    void aRecurringBatchCatchesUpAndKeepsToTheEndOfTheMonth() {
        final TransactionBatch batch = this.world.recurring(1, "MONTHS", "2026-08-31", "2026-12-31");
        balanced(batch, "10", LocalDate.of(2026, 8, 31));
        this.world.active(batch);

        this.world.poster.postDueBatches();
        assertThat(this.world.runDates()).containsExactly(LocalDate.of(2026, 8, 31), LocalDate.of(2026, 9, 30), LocalDate.of(2026, 10, 31),
                LocalDate.of(2026, 11, 30));
        assertThat(this.world.books()).isEqualTo(Map.of("1/" + EXPENSE, 40, "1/" + INCOME, -40));
        assertThat(batch.isActiveStatus()).isTrue();
        assertThat(batch.getNextPostingDate()).isEqualTo(LocalDate.of(2026, 12, 31));

        BatchWorld.today(LocalDate.of(2027, 1, 2));
        this.world.poster.postDueBatches();
        assertThat(this.world.runs).hasSize(5);
        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.POSTED);
        assertThat(this.world.itemsOf(batch).get(0).getValueDate()).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void aBatchThatAlreadyDriftedIsNotPostedTwiceInAMonth() {
        final TransactionBatch batch = this.world.recurring(1, "MONTHS", "2026-08-31", "2027-12-31");
        balanced(batch, "10", LocalDate.of(2026, 8, 31));
        this.world.active(batch);
        BatchWorld.today(LocalDate.of(2026, 10, 1));
        this.world.poster.postDueBatches();
        batch.setNextPostingDate(LocalDate.of(2026, 10, 30));

        BatchWorld.today(LocalDate.of(2026, 11, 1));
        this.world.poster.postDueBatches();

        assertThat(batch.getNextPostingDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(this.world.runs).hasSize(3);
    }

    @Test
    void aRecurringBatchPastItsExpiryEndsWithoutARun() {
        final TransactionBatch batch = this.world.recurring(1, "WEEKS", "2026-12-01", "2026-12-05");
        balanced(batch, "10", LocalDate.of(2026, 12, 1));
        this.world.active(batch);
        batch.setNextPostingDate(LocalDate.of(2026, 12, 8));

        this.world.poster.postDueBatches();

        assertThat(this.world.runs).isEmpty();
        assertThat(batch.status()).isEqualTo(TransactionBatchStatus.POSTED);
    }

    @Test
    void oneBrokenBatchDoesNotStopTheNext() {
        final TransactionBatch broken = this.world.recurring(1, "DAYS", "2026-12-15", "2026-12-15");
        balanced(broken, "10", TODAY);
        this.world.active(broken);
        broken.setFrequencyUnit(99);
        final TransactionBatch good = this.world.oneOff();
        balanced(good, "5", TODAY);
        this.world.active(good);

        this.world.poster.postDueBatches();

        assertThat(good.status()).isEqualTo(TransactionBatchStatus.POSTED);
    }

    @Test
    void aBranchLineNeedsCrossBranchServicingWhenItPosts() {
        final TransactionBatch batch = this.world.oneOff();
        batch.setOfficeId(KAMPALA);
        final TransactionBatchItem line = this.world.add(batch,
                "\"accountType\": \"GL\", \"officeId\": " + JINJA + ", \"glAccountId\": " + EXPENSE, "DEBIT", "10", TODAY);
        this.world.gl(batch, INCOME, "CREDIT", "10", TODAY);
        this.world.active(batch);
        this.world.crossBranchServicing = false;

        this.world.poster.postDueBatches();

        assertThat(line.getStatus()).isEqualTo(TransactionBatchItemStatus.SUSPENDED.getValue());
        assertThat(line.getLastError()).contains("Cross-branch servicing is turned off");
    }

    private void balanced(final TransactionBatch batch, final String amount, final LocalDate date) {
        this.world.gl(batch, EXPENSE, "DEBIT", amount, date);
        this.world.gl(batch, INCOME, "CREDIT", amount, date);
    }
}
