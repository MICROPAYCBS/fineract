/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glbalance.jobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.jobs.service.jobname.JobNameData;
import org.apache.fineract.portfolio.accounting.glbalance.service.GlBalanceSnapshotWritePlatformService;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.transaction.PlatformTransactionManager;

class GlBalanceSnapshotJobsTest {

    private final GlBalanceSnapshotWritePlatformService service = mock(GlBalanceSnapshotWritePlatformService.class);
    private final StepContribution contribution = mock(StepContribution.class);
    private final ChunkContext chunkContext = mock(ChunkContext.class, Answers.RETURNS_DEEP_STUBS);
    private final GlBalanceSnapshotJobConfig config = new GlBalanceSnapshotJobConfig(mock(JobRepository.class),
            mock(PlatformTransactionManager.class), service);

    @Test
    void eachTaskletRunsItsOwnActionForTheJobAndCountsTheRows() {
        when(chunkContext.getStepContext().getStepExecution().getJobExecutionId()).thenReturn(5L);
        when(service.updateSnapshotsIncrementally(5L)).thenReturn(3);
        when(service.backfillSnapshots(5L)).thenReturn(8);

        assertThat(config.glBalanceSnapshotUpdateTasklet().execute(contribution, chunkContext)).isEqualTo(RepeatStatus.FINISHED);
        verify(contribution).incrementWriteCount(3);
        assertThat(config.glBalanceSnapshotBackfillTasklet().execute(contribution, chunkContext)).isEqualTo(RepeatStatus.FINISHED);
        verify(contribution).incrementWriteCount(8);
    }

    @Test
    void jobsAreRegisteredUnderTheNamesTheSchedulerLooksUp() {
        assertThat(config.updateGlBalanceSnapshotsJob().getName()).isEqualTo("UPDATE_GL_BALANCE_SNAPSHOTS");
        assertThat(config.glBalanceSnapshotBackfillJob().getName()).isEqualTo("GL_BALANCE_SNAPSHOT_BACKFILL");
        assertThat(new GlBalanceSnapshotJobNameConfig().glBalanceSnapshotJobNameProvider().provide())
                .extracting(JobNameData::getEnumStyleName, JobNameData::getHumanReadableName)
                .containsExactlyInAnyOrder(tuple("UPDATE_GL_BALANCE_SNAPSHOTS", "Update GL Balance Snapshots"),
                        tuple("GL_BALANCE_SNAPSHOT_BACKFILL", "GL Balance Snapshot Backfill"));
    }
}
