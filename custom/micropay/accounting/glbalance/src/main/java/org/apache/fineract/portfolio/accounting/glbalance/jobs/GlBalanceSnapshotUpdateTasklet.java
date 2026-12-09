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

import lombok.RequiredArgsConstructor;
import org.apache.fineract.portfolio.accounting.glbalance.service.GlBalanceSnapshotWritePlatformService;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

@RequiredArgsConstructor
public class GlBalanceSnapshotUpdateTasklet implements Tasklet {

    private final GlBalanceSnapshotWritePlatformService glBalanceSnapshotWritePlatformService;

    @Override
    public RepeatStatus execute(final StepContribution contribution, final ChunkContext chunkContext) {
        final Long jobExecutionId = chunkContext.getStepContext().getStepExecution().getJobExecutionId();
        final int rows = glBalanceSnapshotWritePlatformService.updateSnapshotsIncrementally(jobExecutionId);
        contribution.incrementWriteCount(rows);
        return RepeatStatus.FINISHED;
    }
}
