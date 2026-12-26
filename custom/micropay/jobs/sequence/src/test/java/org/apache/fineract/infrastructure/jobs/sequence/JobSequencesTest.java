/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.sequence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.businessdate.service.BusinessDateWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.serialization.ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetailRepository;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobRunHistory;
import org.apache.fineract.infrastructure.jobs.sequence.api.JobSequenceApiResource;
import org.apache.fineract.infrastructure.jobs.sequence.data.JobSequenceData;
import org.apache.fineract.infrastructure.jobs.sequence.data.JobSequenceRequest;
import org.apache.fineract.infrastructure.jobs.sequence.data.JobSequenceRunData;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequence;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRepository;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRun;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunHistoryRepository;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunRepository;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunStatus;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunStep;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunStepRepository;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceStepRepository;
import org.apache.fineract.infrastructure.jobs.sequence.exception.JobSequenceDomainRuleException;
import org.apache.fineract.infrastructure.jobs.sequence.exception.JobSequenceNotFoundException;
import org.apache.fineract.infrastructure.jobs.sequence.exception.JobSequenceRunNotFoundException;
import org.apache.fineract.infrastructure.jobs.sequence.serialization.JobSequenceCommandFromApiJsonDeserializer;
import org.apache.fineract.infrastructure.jobs.sequence.service.JobSequenceExecutionServiceImpl;
import org.apache.fineract.infrastructure.jobs.sequence.service.JobSequenceReadPlatformServiceImpl;
import org.apache.fineract.infrastructure.jobs.sequence.service.JobSequenceWritePlatformServiceImpl;
import org.apache.fineract.infrastructure.jobs.service.JobRegisterService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Job sequences from the request to the finished run: the real services on repositories that keep one sequence and its
 * run.
 */
class JobSequencesTest {

    private static final String DATE_STEP = "{'stepOrder':%d,'stepType':'operation','operationCode':'advance_business_date'%s}";
    private static final String JOB_STEP = "{'stepOrder':%d,'stepType':'SCHEDULER_JOB','jobShortName':' LA_COB '%s}";

    private final JobSequenceRepository sequences = mock(JobSequenceRepository.class);
    private final JobSequenceStepRepository steps = mock(JobSequenceStepRepository.class);
    private final JobSequenceRunRepository runs = mock(JobSequenceRunRepository.class);
    private final JobSequenceRunStepRepository runSteps = mock(JobSequenceRunStepRepository.class);
    private final ScheduledJobDetailRepository jobs = mock(ScheduledJobDetailRepository.class);
    private final JobSequenceRunHistoryRepository history = mock(JobSequenceRunHistoryRepository.class);
    private final JobRegisterService scheduler = mock(JobRegisterService.class);
    private final BusinessDateWritePlatformService businessDate = mock(BusinessDateWritePlatformService.class);
    private final ThreadPoolTaskExecutor pool = mock(ThreadPoolTaskExecutor.class);
    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private final ScheduledJobDetail job = mock(ScheduledJobDetail.class);
    private final JobSequenceExecutionServiceImpl execution = new JobSequenceExecutionServiceImpl(this.sequences, this.runs, this.runSteps,
            this.jobs, this.history, this.scheduler, this.businessDate, this.pool, mock(PlatformTransactionManager.class));
    private final JobSequenceWritePlatformServiceImpl writes = new JobSequenceWritePlatformServiceImpl(this.context, this.sequences,
            this.steps, this.runs, new JobSequenceCommandFromApiJsonDeserializer(new FromJsonHelper(), this.jobs), this.execution);
    private final JobSequenceReadPlatformServiceImpl reads = new JobSequenceReadPlatformServiceImpl(this.context, this.sequences,
            this.runs);
    private final JobSequenceApiResource api = new JobSequenceApiResource(this.reads, this.execution,
            new DefaultToApiJsonSerializer<JobSequenceRequest>(new ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson(), null,
                    null),
            this.commands);
    private JobSequenceRun run;

    @BeforeEach
    void setUp() {
        signIn();
        final AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(9L);
        when(this.context.authenticatedUser()).thenReturn(user);
        when(this.sequences.saveAndFlush(any())).thenAnswer(call -> {
            final JobSequence saved = call.getArgument(0);
            saved.setId(1L);
            when(this.sequences.findByIdWithSteps(1L)).thenReturn(Optional.of(saved));
            when(this.sequences.findById(1L)).thenReturn(Optional.of(saved));
            when(this.sequences.findAll()).thenReturn(List.of(saved));
            when(this.sequences.existsById(1L)).thenReturn(true);
            return saved;
        });
        when(this.runs.saveAndFlush(any())).thenAnswer(call -> {
            this.run = call.getArgument(0);
            this.run.setId(10L);
            when(this.runs.findById(10L)).thenReturn(Optional.of(this.run));
            when(this.runs.findByIdWithSteps(10L)).thenReturn(Optional.of(this.run));
            when(this.runs.findBySequenceIdOrderByStartedAtDesc(1L)).thenReturn(List.of(this.run));
            return this.run;
        });
        when(this.runSteps.saveAndFlush(any())).thenAnswer(call -> {
            final JobSequenceRunStep step = call.getArgument(0);
            if (step.getId() == null) {
                step.setId(100L + step.getStepOrder());
                this.run.getSteps().add(step);
            }
            return step;
        });
        when(this.runSteps.findById(anyLong())).thenAnswer(
                call -> this.run.getSteps().stream().filter(step -> step.getId().equals(call.<Long>getArgument(0))).findFirst());
        when(this.jobs.existsByShortName("LA_COB")).thenReturn(true);
        when(this.jobs.findIdByShortName("LA_COB")).thenReturn(Optional.of(5L));
        when(this.jobs.findByJobId(5L)).thenReturn(this.job);
        when(this.job.isActiveSchedular()).thenReturn(true);
        doAnswer(call -> {
            call.<Runnable>getArgument(0).run();
            signIn(); // the worker clears the thread it ran on
            return null;
        }).when(this.pool).execute(any());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aSequenceIsStoredInStepOrderAndReadBack() {
        assertEquals(1L, create(step(DATE_STEP, 2, ",'enabled':false,'stopOnFailure':false"), step(JOB_STEP, 1, "")));
        final JobSequenceData read = this.api.retrieveOne(1L);
        assertThat(read).extracting("id", "name", "description", "active").containsExactly(1L, "Night", "Every night", true);
        assertThat(read.getSteps()).extracting("stepOrder", "stepType", "jobShortName", "operationCode", "enabled", "stopOnFailure")
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1, "SCHEDULER_JOB", "LA_COB", null, true, true),
                        org.assertj.core.groups.Tuple.tuple(2, "OPERATION", null, "advance_business_date", false, false));
        assertThat(this.api.retrieveAll()).hasSize(1);
        assertThrows(JobSequenceNotFoundException.class, () -> this.reads.retrieveOne(2L));
    }

    @Test
    void theRequestIsChecked() {
        assertThat(faults(" ")).hasSize(1);
        assertThat(faults("{'name':'','steps':[]}")).contains("name", "steps");
        assertThat(faults("{'name':'N','steps':'x'}")).containsOnly("steps");
        assertThat(faults("{'name':'N','steps':[null,3]}")).contains("steps[0]", "steps[1]");
        assertThat(faults(
                "{'name':'N','steps':[" + step(DATE_STEP, 1, ",'jobShortName':'LA_COB'") + "," + step(JOB_STEP, 1, ",'operationCode':'X'")
                        + ",{'stepOrder':3,'stepType':'X'},{},{'stepOrder':4,'stepType':'OPERATION','operationCode':'X'},"
                        + "{'stepOrder':5,'stepType':'SCHEDULER_JOB','jobShortName':'NOPE'}]}"))
                .containsExactly("steps[0].jobShortName", "steps[1].stepOrder", "steps[1].operationCode", "steps[2].stepType",
                        "steps[3].stepOrder", "steps[3].stepType", "steps[4].operationCode", "steps[5].jobShortName");
    }

    @Test
    void aSequenceInUseIsNotChanged() {
        create(step(DATE_STEP, 1, ""));
        this.writes.update(1L, command("{'name':'Day','active':false,'steps':[" + step(DATE_STEP, 3, "") + "]}"));
        verify(this.steps).deleteBySequenceId(1L);
        assertThat(this.reads.retrieveOne(1L)).extracting("name", "active").containsExactly("Day", false);
        assertRule("inactive", () -> this.writes.execute(1L));

        final JsonCommand again = command("{'name':'Night','steps':[" + step(DATE_STEP, 1, "") + "]}");
        when(this.runs.existsBySequenceIdAndStatus(1L, JobSequenceRunStatus.RUNNING)).thenReturn(true);
        assertRule("cannot.update.while.running", () -> this.writes.update(1L, again));
        assertRule("cannot.delete.while.running", () -> this.writes.delete(1L));
        when(this.sequences.existsByNameIgnoreCaseAndIdNot("Night", 1L)).thenReturn(true);
        when(this.sequences.existsByNameIgnoreCase("Night")).thenReturn(true);
        assertThrows(PlatformDataIntegrityException.class, () -> this.writes.update(1L, again));
        assertThrows(PlatformDataIntegrityException.class, () -> this.writes.create(again));
        assertThrows(JobSequenceNotFoundException.class, () -> this.writes.update(2L, again));
        assertThrows(JobSequenceNotFoundException.class, () -> this.writes.delete(2L));
        when(this.runs.existsBySequenceIdAndStatus(1L, JobSequenceRunStatus.RUNNING)).thenReturn(false);
        this.writes.delete(1L);
        verify(this.sequences).delete(any());
    }

    @Test
    void aRunGoesThroughItsStepsInTheBackground() throws Exception {
        create(step(JOB_STEP, 1, ""), step(DATE_STEP, 2, ""), step(DATE_STEP, 3, ",'enabled':false"));
        jobRuns("success", null);
        assertEquals(10L, this.writes.execute(1L).getSubResourceId());
        final JobSequenceRunData read = this.api.retrieveRun(1L, 10L);
        assertThat(read).extracting("sequenceName", "triggeredByUserId", "status", "errorMessage").containsExactly("Night", 9L, "COMPLETED",
                null);
        assertThat(read.getSteps()).extracting("status").containsExactly("COMPLETED", "COMPLETED");
        assertEquals(5L, read.getSteps().get(0).getSchedulerJobId());
        verify(this.businessDate, times(1)).increaseDateByTypeByOneDay(BusinessDateType.BUSINESS_DATE);
        assertThat(this.api.retrieveRuns(1L)).hasSize(1);
        assertThrows(JobSequenceRunNotFoundException.class, () -> this.reads.retrieveRun(1L, 11L));
        assertThrows(JobSequenceNotFoundException.class, () -> this.reads.retrieveRun(2L, 10L));
        assertThrows(JobSequenceNotFoundException.class, () -> this.reads.retrieveRuns(2L));
        when(this.sequences.existsById(2L)).thenReturn(true);
        assertThrows(JobSequenceRunNotFoundException.class, () -> this.reads.retrieveRun(2L, 10L), "a run of another sequence");
    }

    @Test
    void aFailedJobStopsTheRunBeforeTheDateMoves() throws Exception {
        create(step(JOB_STEP, 1, ""), step(DATE_STEP, 2, ""));
        jobRuns("failed", "Loan 7 is locked\n at java.lang");
        this.writes.execute(1L);
        assertThat(this.run.getErrorMessage()).isEqualTo("Step 1: Scheduler job LA_COB failed: Loan 7 is locked");
        jobRuns("failed", null);
        this.writes.execute(1L);
        assertThat(this.run.getErrorMessage()).isEqualTo("Step 1: Scheduler job LA_COB failed");
        verify(this.businessDate, never()).increaseDateByTypeByOneDay(any());
    }

    @Test
    void aJobWithoutAFreshResultHasFailed() {
        create(step(JOB_STEP, 1, ""));
        jobRuns("success", null);
        when(this.history.findLatestByJobId(anyLong(), any())).thenReturn(List.of());
        this.writes.execute(1L);
        assertThat(this.run.getErrorMessage()).contains("recorded no result");
        final ScheduledJobRunHistory old = mock(ScheduledJobRunHistory.class);
        when(old.getStartTime()).thenReturn(Instant.EPOCH);
        when(this.history.findLatestByJobId(anyLong(), any())).thenReturn(List.of(old));
        jobStarts();
        this.writes.execute(1L);
        assertThat(this.run.getErrorMessage()).contains("recorded no result");
    }

    @Test
    void aJobThatIsMissingOrOffIsSkipped() {
        create(step(JOB_STEP, 1, ""));
        when(this.job.isActiveSchedular()).thenReturn(false);
        this.writes.execute(1L);
        assertThat(this.run.getSteps()).extracting(JobSequenceRunStep::getStatus).containsExactly(JobSequenceRunStatus.SKIPPED);
        when(this.jobs.findByJobId(5L)).thenReturn(null);
        this.writes.execute(1L);
        when(this.jobs.findIdByShortName("LA_COB")).thenReturn(Optional.empty());
        this.writes.execute(1L);
        assertEquals(JobSequenceRunStatus.COMPLETED, this.run.getStatus());
        verify(this.scheduler, never()).executeJobWithParameters(any(), any());
    }

    @Test
    void aJobThatDisappearsWhileRunningFails() {
        create(step(JOB_STEP, 1, ""));
        when(this.jobs.findByJobId(5L)).thenReturn(this.job, this.job, null);
        this.writes.execute(1L);
        assertThat(this.run.getErrorMessage()).contains("disappeared during execution");
    }

    @Test
    void theReasonIsTheOneAPersonCanRead() throws Exception {
        create(step(DATE_STEP, 1, ""));
        doThrow(new PlatformApiDataValidationException(List.of(ApiParameterError.generalError("c", "Date is closed"))))
                .when(this.businessDate).increaseDateByTypeByOneDay(any());
        this.writes.execute(1L);
        assertThat(this.run.getErrorMessage()).endsWith("failed: Date is closed");
        doThrow(new IllegalStateException()).when(this.businessDate).increaseDateByTypeByOneDay(any());
        this.writes.execute(1L);
        assertThat(this.run.getErrorMessage()).endsWith("failed: IllegalStateException");
        doThrow(new IllegalStateException("y".repeat(3000))).when(this.businessDate).increaseDateByTypeByOneDay(any());
        this.writes.execute(1L);
        assertThat(this.run.getErrorMessage()).hasSize(2000);
    }

    @Test
    void anUnexpectedFaultOfTheWorkerIsRecorded() {
        create(step(DATE_STEP, 1, ""));
        doThrow(new IllegalStateException("database away")).when(this.runSteps).saveAndFlush(any());
        this.writes.execute(1L);
        assertEquals("Run stopped unexpectedly: database away", this.run.getErrorMessage());
        assertEquals(JobSequenceRunStatus.FAILED, this.run.getStatus());
    }

    @Test
    void lookingAtARunWhoseServerDiedClosesIt() {
        create(step(DATE_STEP, 1, ""));
        doAnswer(call -> null).when(this.pool).execute(any());
        this.writes.execute(1L);
        assertEquals("RUNNING", this.api.retrieveRun(1L, 10L).getStatus());
        when(this.runs.findBySequenceIdAndStatus(1L, JobSequenceRunStatus.RUNNING)).thenReturn(List.of(this.run));
        this.run.setLastHeartbeatAt(null);
        assertEquals("RUNNING", this.api.retrieveRuns(1L).get(0).getStatus(), "started a moment ago");
        this.run.setStartedAt(this.run.getStartedAt().minusHours(1));
        assertThat(this.api.retrieveRuns(1L).get(0)).extracting("status", "errorMessage").first().isEqualTo("FAILED");
        assertThat(this.run.getErrorMessage()).endsWith("before the run finished. Later steps did not run.");
    }

    @Test
    void everyRequestBecomesItsCommand() {
        final JobSequenceRequest request = new JobSequenceRequest();
        request.setName("Night");
        this.api.create(request);
        this.api.update(1L, request);
        this.api.delete(1L);
        this.api.execute(1L, "Execute");
        this.api.cancelRun(1L, 10L, "cancel");
        final ArgumentCaptor<CommandWrapper> sent = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(this.commands, times(5)).logCommandSource(sent.capture());
        assertThat(sent.getAllValues().get(0).getJson()).contains("Night");
        assertThat(sent.getAllValues()).extracting(CommandWrapper::actionName).startsWith("CREATE", "UPDATE", "DELETE", "EXECUTE");
        assertThrows(UnrecognizedQueryParamException.class, () -> this.api.execute(1L, null));
        assertThrows(UnrecognizedQueryParamException.class, () -> this.api.execute(1L, "x"));
        assertThrows(UnrecognizedQueryParamException.class, () -> this.api.cancelRun(1L, 10L, null));
        assertThrows(UnrecognizedQueryParamException.class, () -> this.api.cancelRun(1L, 10L, "x"));
    }

    private static void signIn() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 15))));
    }

    private void jobRuns(final String status, final String error) {
        final ScheduledJobRunHistory last = mock(ScheduledJobRunHistory.class);
        when(last.getStatus()).thenReturn(status);
        when(last.getErrorMessage()).thenReturn(error);
        when(this.history.findLatestByJobId(anyLong(), any())).thenReturn(List.of(last));
        jobStarts();
    }

    private void jobStarts() {
        final Instant before = this.job.getPreviousRunStartTime();
        doAnswer(call -> {
            when(this.job.getPreviousRunStartTime()).thenReturn(before == null ? Instant.now() : before.plusSeconds(60));
            return null;
        }).when(this.scheduler).executeJobWithParameters(any(), any());
    }

    private Long create(final String... stepsJson) {
        return this.writes.create(command("{'name':' Night ','description':'Every night','steps':[" + String.join(",", stepsJson) + "]}"))
                .getResourceId();
    }

    private static String step(final String template, final int order, final String more) {
        return template.formatted(order, more);
    }

    private List<String> faults(final String json) {
        return assertThrows(PlatformApiDataValidationException.class, () -> this.writes.create(command(json))).getErrors().stream()
                .map(ApiParameterError::getParameterName).map(String::valueOf).distinct().toList();
    }

    private static void assertRule(final String code, final org.junit.jupiter.api.function.Executable call) {
        assertEquals("error.msg.job.sequence." + code,
                assertThrows(JobSequenceDomainRuleException.class, call).getGlobalisationMessageCode());
    }

    private static JsonCommand command(final String json) {
        return JsonCommand.fromExistingCommand(1L, json, JsonParser.parseString(json.isBlank() ? "{}" : json), new FromJsonHelper(), null,
                null, null, null, null, null, null, null, null);
    }
}
