/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.jobs;

import lombok.RequiredArgsConstructor;
import org.apache.fineract.treasury.service.TreasuryFxRevaluationService;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

/**
 * Revalues the foreign currency GL balances of the closed business day and evaluates the net open position limits. A
 * currency that fails is logged; the job does not fail.
 */
@RequiredArgsConstructor
public class TreasuryFxRevaluationTasklet implements Tasklet {

    private final TreasuryFxRevaluationService revaluationService;

    @Override
    public RepeatStatus execute(final StepContribution contribution, final ChunkContext chunkContext) {
        contribution.incrementWriteCount(this.revaluationService.runClosedDay());
        return RepeatStatus.FINISHED;
    }
}
