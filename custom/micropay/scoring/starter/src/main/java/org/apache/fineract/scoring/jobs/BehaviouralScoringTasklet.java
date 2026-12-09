/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.jobs;

import lombok.RequiredArgsConstructor;
import org.apache.fineract.scoring.limit.BehaviouralScoringService;
import org.apache.fineract.scoring.limit.BehaviouralScoringService.RunSummary;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

@RequiredArgsConstructor
public class BehaviouralScoringTasklet implements Tasklet {

    private final BehaviouralScoringService behaviouralScoringService;

    @Override
    public RepeatStatus execute(final StepContribution contribution, final ChunkContext chunkContext) {
        final RunSummary summary = this.behaviouralScoringService.runAll();
        contribution.incrementWriteCount(summary.scored());
        contribution.incrementWriteSkipCount(summary.failed());
        return RepeatStatus.FINISHED;
    }
}
