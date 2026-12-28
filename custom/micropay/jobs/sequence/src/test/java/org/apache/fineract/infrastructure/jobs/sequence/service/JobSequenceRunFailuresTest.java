/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.sequence.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.service.BusinessDateWritePlatformService;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.FineractContext;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetailRepository;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistory;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequence;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRepository;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRun;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunHistoryRepository;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunRepository;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunStatus;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunStep;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunStepRepository;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceStep;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceStepType;
import org.apache.fineract.infrastructure.jobs.sequence.exception.JobSequenceDomainRuleException;
import org.apache.fineract.infrastructure.jobs.sequence.exception.JobSequenceNotFoundException;
import org.apache.fineract.infrastructure.jobs.service.JobRegisterService;
import org.apache.fineract.infrastructure.jobs.service.SchedulerServiceConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * What a sequence run records when something goes wrong: a job that is missing, fails or leaves no result, a run that
 * is cancelled or interrupted, and a worker that stops unexpectedly.
 */
class JobSequenceRunFailuresTest {

    private static final long RUN_ID = 10L;
    private static final long JOB_ID = 7L;
    private static final Instant STARTED = Instant.parse("2026-12-15T20:00:00Z");

    private final JobSequenceRepository sequences = mock(JobSequenceRepository.class);
    private final JobSequenceRunRepository runs = mock(JobSequenceRunRepository.class);
    private final JobSequenceRunStepRepository steps = mock(JobSequenceRunStepRepository.class);
    private final ScheduledJobDetailRepository jobs = mock(ScheduledJobDetailRepository.class);
    private final JobSequenceRunHistoryRepository history = mock(JobSequenceRunHistoryRepository.class);
    private final JobRegisterService register = mock(JobRegisterService.class);
    private final BusinessDateWritePlatformService businessDate = mock(BusinessDateWritePlatformService.class);
    private final ThreadPoolTaskExecutor executor = mock(ThreadPoolTaskExecutor.class);
    private final List<JobSequenceRunStep> recorded = new ArrayList<>();
    private final JobSequence sequence = new JobSequence();
    private final JobSequenceRun run = new JobSequenceRun();
    private final ScheduledJobDetail job = new ScheduledJobDetail().setActiveSchedular(true).setCurrentlyRunning(false);
    private JobSequenceExecutionServiceImpl service;
    private MockedStatic<ThreadLocalContextUtil> threadLocal;

    @BeforeEach
    void setUp() {
        this.threadLocal = Mockito.mockStatic(ThreadLocalContextUtil.class);
        this.threadLocal.when(ThreadLocalContextUtil::getContext).thenReturn(mock(FineractContext.class));
        final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        this.service = new JobSequenceExecutionServiceImpl(this.sequences, this.runs, this.steps, this.jobs, this.history, this.register,
                this.businessDate, this.executor, transactions);

        this.sequence.setId(1L);
        this.sequence.setActive(true);
        this.sequence.setSteps(List.of(schedulerStep("LA_ECOB")));
        this.run.setId(RUN_ID);
        this.run.setSequence(this.sequence);
        this.run.setStatus(JobSequenceRunStatus.RUNNING);
        this.run.setSteps(new ArrayList<>());
        when(this.sequences.findByIdWithSteps(1L)).thenReturn(Optional.of(this.sequence));
        when(this.runs.findById(RUN_ID)).thenReturn(Optional.of(this.run));
        when(this.runs.findByIdWithSteps(RUN_ID)).thenReturn(Optional.of(this.run));
        when(this.steps.saveAndFlush(any())).thenAnswer(call -> {
            final JobSequenceRunStep step = call.getArgument(0);
            if (step.getId() == null) {
                step.setId(100L + this.recorded.size());
                this.recorded.add(step);
            }
            return step;
        });
        when(this.steps.findById(anyLong()))
                .thenAnswer(call -> this.recorded.stream().filter(s -> s.getId().equals(call.getArgument(0))).findFirst());
        when(this.jobs.findIdByShortName("LA_ECOB")).thenReturn(Optional.of(JOB_ID));
        when(this.jobs.findByJobId(JOB_ID)).thenReturn(this.job);
        doAnswer(call -> this.job.setPreviousRunStartTime(STARTED)).when(this.register).executeJobWithParameters(JOB_ID, null);
    }

    @AfterEach
    void tearDown() {
        this.threadLocal.close();
    }

    private static JobSequenceStep schedulerStep(final String shortName) {
        final JobSequenceStep step = new JobSequenceStep();
        step.setId(1L);
        step.setStepOrder(1);
        step.setStepType(JobSequenceStepType.SCHEDULER_JOB);
        step.setJobShortName(shortName);
        step.setEnabled(true);
        step.setStopOnFailure(true);
        return step;
    }

    private void lastResult(final String status, final String error, final Instant start) {
        when(this.history.findLatestByJobId(eq(JOB_ID), any()))
                .thenReturn(List.of(new ScheduledJobRunHistory().setStatus(status).setErrorMessage(error).setStartTime(start)));
    }

    private void assertStepFailed(final String reason) {
        assertThat(this.recorded).singleElement().satisfies(step -> {
            assertThat(step.getStatus()).isEqualTo(JobSequenceRunStatus.FAILED);
            assertThat(step.getErrorMessage()).isEqualTo(reason);
        });
        assertThat(this.run.getStatus()).isEqualTo(JobSequenceRunStatus.FAILED);
        assertThat(this.run.getErrorMessage()).isEqualTo("Step 1: " + reason);
    }

    // ---- starting

    @Test
    void anUnknownOrInactiveSequenceIsNotStarted() {
        assertThatThrownBy(() -> this.service.startExecution(2L, 9L)).isInstanceOf(JobSequenceNotFoundException.class);
        this.sequence.setActive(false);
        assertThatThrownBy(() -> this.service.startExecution(1L, 9L)).isInstanceOf(JobSequenceDomainRuleException.class)
                .hasMessageContaining("inactive");

        verify(this.runs, never()).saveAndFlush(any());
        verifyNoInteractions(this.executor);
    }

    private Runnable queuedWorker() {
        when(this.runs.saveAndFlush(any())).thenAnswer(call -> {
            call.<JobSequenceRun>getArgument(0).setId(RUN_ID);
            return call.getArgument(0);
        });
        this.service.startExecution(1L, 9L);
        final ArgumentCaptor<Runnable> worker = ArgumentCaptor.forClass(Runnable.class);
        verify(this.executor).execute(worker.capture());
        return worker.getValue();
    }

    @Test
    void aWorkerThatStopsUnexpectedlyClosesTheRunWithTheReason() {
        final Runnable worker = queuedWorker();
        when(this.sequences.findByIdWithSteps(1L)).thenThrow(new IllegalStateException("connection lost\n\tat a.b"));

        worker.run();

        assertThat(this.run.getStatus()).isEqualTo(JobSequenceRunStatus.FAILED);
        assertThat(this.run.getErrorMessage()).isEqualTo("Run stopped unexpectedly: connection lost");
        this.threadLocal.verify(ThreadLocalContextUtil::reset);
    }

    @Test
    void aWorkerThatCannotEvenRecordTheReasonStillCleansUp() {
        final Runnable worker = queuedWorker();
        when(this.runs.findByIdWithSteps(RUN_ID)).thenReturn(Optional.empty());

        worker.run();

        this.threadLocal.verify(ThreadLocalContextUtil::reset);
    }

    // ---- steps

    @Test
    void aSequenceWithoutEnabledStepsCompletesAtOnce() {
        this.sequence.getSteps().getFirst().setEnabled(false);

        this.service.executeRun(RUN_ID);

        assertThat(this.run.getStatus()).isEqualTo(JobSequenceRunStatus.COMPLETED);
        assertThat(this.recorded).isEmpty();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { " ", "UNKNOWN", "GONE" })
    void aStepWhoseJobIsNotThereIsSkippedAndTheRunCompletes(final String shortName) {
        this.sequence.setSteps(List.of(schedulerStep(shortName)));
        when(this.jobs.findIdByShortName("GONE")).thenReturn(Optional.of(8L));

        this.service.executeRun(RUN_ID);

        assertThat(this.recorded).singleElement().satisfies(step -> {
            assertThat(step.getStatus()).isEqualTo(JobSequenceRunStatus.SKIPPED);
            assertThat(step.getErrorMessage()).isEqualTo("Skipped, inactive");
        });
        assertThat(this.run.getStatus()).isEqualTo(JobSequenceRunStatus.COMPLETED);
        verifyNoInteractions(this.register);
    }

    @Test
    void aJobRemovedOrSwitchedOffJustBeforeItStartsFailsTheStep() {
        when(this.jobs.findIdByShortName("LA_ECOB")).thenReturn(Optional.of(JOB_ID)).thenReturn(Optional.of(JOB_ID))
                .thenReturn(Optional.empty());
        this.service.executeRun(RUN_ID);
        assertStepFailed("Unknown scheduler job short name LA_ECOB");

        this.recorded.clear();
        this.run.setStatus(JobSequenceRunStatus.RUNNING);
        when(this.jobs.findIdByShortName("LA_ECOB")).thenReturn(Optional.of(JOB_ID));
        when(this.jobs.findByJobId(JOB_ID)).thenReturn(this.job, new ScheduledJobDetail().setActiveSchedular(false));
        this.service.executeRun(RUN_ID);
        assertStepFailed("Scheduler job LA_ECOB is missing or inactive");
        verifyNoInteractions(this.register);
    }

    @Test
    void aJobThatDisappearsWhileItIsWaitedForFailsTheStep() {
        when(this.jobs.findByJobId(JOB_ID)).thenReturn(this.job, this.job, null);

        this.service.executeRun(RUN_ID);

        assertStepFailed("Scheduler job LA_ECOB disappeared during execution");
    }

    @Test
    void aJobWithoutAResultOfThisRunFailsTheStep() {
        this.service.executeRun(RUN_ID);
        assertStepFailed("Scheduler job LA_ECOB finished but recorded no result");

        this.recorded.clear();
        this.run.setStatus(JobSequenceRunStatus.RUNNING);
        this.job.setPreviousRunStartTime(null);
        lastResult(SchedulerServiceConstants.STATUS_SUCCESS, null, STARTED.minusSeconds(86400));
        this.service.executeRun(RUN_ID);
        assertStepFailed("Scheduler job LA_ECOB finished but recorded no result");
    }

    @Test
    void aJobThatFailedWithoutAMessageFailsTheStep() {
        lastResult(SchedulerServiceConstants.STATUS_FAILED, null, STARTED);

        this.service.executeRun(RUN_ID);

        assertStepFailed("Scheduler job LA_ECOB failed");
    }

    @Test
    void aLongReasonIsCutToWhatTheTableHolds() {
        lastResult(SchedulerServiceConstants.STATUS_FAILED, "x".repeat(3000), STARTED);

        this.service.executeRun(RUN_ID);

        assertThat(this.recorded.getFirst().getErrorMessage()).hasSize(2000);
        assertThat(this.run.getErrorMessage()).hasSize(2000);
    }

    @Test
    void theRunWaitsForAJobThatIsStillRunning() {
        this.job.setPreviousRunStartTime(STARTED.minusSeconds(86400));
        final ScheduledJobDetail running = new ScheduledJobDetail().setActiveSchedular(true).setCurrentlyRunning(true)
                .setPreviousRunStartTime(STARTED);
        when(this.jobs.findByJobId(JOB_ID)).thenReturn(this.job, this.job, running, this.job);
        lastResult(SchedulerServiceConstants.STATUS_SUCCESS, null, STARTED);

        this.service.executeRun(RUN_ID);

        assertThat(this.recorded.getFirst().getStatus()).isEqualTo(JobSequenceRunStatus.COMPLETED);
        assertThat(this.run.getStatus()).isEqualTo(JobSequenceRunStatus.COMPLETED);
        verify(this.runs).touchHeartbeat(eq(RUN_ID), any());
    }

    @Test
    void aWorkerThreadThatIsInterruptedWhileWaitingFailsTheStep() {
        doAnswer(call -> {
            Thread.currentThread().interrupt();
            return null;
        }).when(this.register).executeJobWithParameters(JOB_ID, null);

        this.service.executeRun(RUN_ID);

        assertThat(Thread.interrupted()).isTrue(); // also clears it for the next test
        assertStepFailed("Interrupted while waiting for job LA_ECOB");
    }

    @Test
    void aRunCancelledWhileItsJobRunsIsLeftAsTheCancellationMadeIt() {
        doAnswer(call -> {
            this.run.setStatus(JobSequenceRunStatus.CANCELLED);
            this.recorded.getFirst().setStatus(JobSequenceRunStatus.CANCELLED);
            return null;
        }).when(this.register).executeJobWithParameters(JOB_ID, null);

        this.service.executeRun(RUN_ID);

        assertThat(this.run.getStatus()).isEqualTo(JobSequenceRunStatus.CANCELLED);
        assertThat(this.recorded.getFirst().getStatus()).isEqualTo(JobSequenceRunStatus.CANCELLED);
        verify(this.runs, never()).saveAndFlush(any());
    }

    @Test
    void aStepClosedByTheCancellationKeepsThatStatusWhateverItsOutcome() throws Exception {
        final JobSequenceStep advance = schedulerStep(null);
        advance.setStepType(JobSequenceStepType.OPERATION);
        advance.setOperationCode("ADVANCE_BUSINESS_DATE");
        this.sequence.setSteps(List.of(advance));
        doAnswer(call -> {
            this.recorded.getFirst().setStatus(JobSequenceRunStatus.CANCELLED);
            this.run.setStatus(JobSequenceRunStatus.CANCELLED);
            return null;
        }).when(this.businessDate).increaseDateByTypeByOneDay(any());
        this.service.executeRun(RUN_ID);
        assertThat(this.recorded.getFirst().getStatus()).isEqualTo(JobSequenceRunStatus.CANCELLED);
        assertThat(this.run.getStatus()).isEqualTo(JobSequenceRunStatus.CANCELLED);

        this.recorded.clear();
        this.run.setStatus(JobSequenceRunStatus.RUNNING);
        doAnswer(call -> {
            this.recorded.getFirst().setStatus(JobSequenceRunStatus.CANCELLED);
            this.run.setStatus(JobSequenceRunStatus.CANCELLED);
            throw new IllegalStateException("boom");
        }).when(this.businessDate).increaseDateByTypeByOneDay(any());
        this.service.executeRun(RUN_ID);
        assertThat(this.recorded.getFirst().getStatus()).isEqualTo(JobSequenceRunStatus.CANCELLED);
        assertThat(this.run.getStatus()).isEqualTo(JobSequenceRunStatus.CANCELLED);
    }

    // ---- interrupted runs

    @Test
    void aRunFromBeforeHeartbeatsIsJudgedByItsStart() {
        this.run.setStartedAt(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        when(this.runs.findBySequenceIdAndStatus(1L, JobSequenceRunStatus.RUNNING)).thenReturn(List.of(this.run));
        this.service.closeInterruptedRuns(1L);
        assertThat(this.run.getStatus()).isEqualTo(JobSequenceRunStatus.RUNNING);

        this.run.setStartedAt(null);
        this.service.closeInterruptedRuns(1L);
        assertThat(this.run.getStatus()).isEqualTo(JobSequenceRunStatus.FAILED);
        assertThat(this.run.getErrorMessage()).contains("before the run finished");
    }

    @Test
    void theInterruptionNamesTheOperationWhenThereIsNoJob() {
        final JobSequenceRunStep step = new JobSequenceRunStep();
        step.setStepOrder(3);
        assertThat(JobSequenceExecutionServiceImpl.interruptedRunMessage(step)).contains("during step 3. Later");
        step.setOperationCode("ADVANCE_BUSINESS_DATE");
        assertThat(JobSequenceExecutionServiceImpl.interruptedRunMessage(step)).contains("during step 3 (ADVANCE_BUSINESS_DATE).");
    }

    // ---- reasons

    @Test
    void theReasonIsReadableForEveryKindOfFailure() {
        final ApiParameterError error = ApiParameterError.parameterError("code", "The date is required", "date");
        assertThat(JobSequenceExecutionServiceImpl.describeFailure(new PlatformApiDataValidationException(List.of(error, error))))
                .isEqualTo("The date is required");
        assertThat(JobSequenceExecutionServiceImpl.describeFailure(new IllegalStateException())).isEqualTo("IllegalStateException");
        assertThat(JobSequenceExecutionServiceImpl.describeFailure(new IllegalStateException(" "))).isEqualTo("IllegalStateException");
        assertThat(JobSequenceExecutionServiceImpl.describeFailure(new IllegalStateException(" boom \nat x"))).isEqualTo("boom");
    }

    @Test
    void aFailureOfTheOperationNamesIt() throws Exception {
        final JobSequenceStep advance = schedulerStep(null);
        advance.setStepType(JobSequenceStepType.OPERATION);
        advance.setOperationCode("ADVANCE_BUSINESS_DATE");
        this.sequence.setSteps(List.of(advance));
        doThrow(new IllegalStateException("not enabled")).when(this.businessDate).increaseDateByTypeByOneDay(any());

        this.service.executeRun(RUN_ID);

        assertStepFailed("Sequence operation ADVANCE_BUSINESS_DATE failed: not enabled");
    }
}
