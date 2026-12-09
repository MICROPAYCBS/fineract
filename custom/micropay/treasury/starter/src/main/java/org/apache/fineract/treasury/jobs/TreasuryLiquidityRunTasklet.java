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
import org.apache.fineract.treasury.service.TreasuryLiquidityRunService;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

/**
 * Builds the maturity ladder of every organisation currency for the business date, with the default rule set and the
 * active assumption set, replacing that date's earlier run. A currency that fails is logged; the job does not fail.
 */
@RequiredArgsConstructor
public class TreasuryLiquidityRunTasklet implements Tasklet {

    private final TreasuryLiquidityRunService liquidityRunService;

    @Override
    public RepeatStatus execute(final StepContribution contribution, final ChunkContext chunkContext) {
        contribution.incrementWriteCount(this.liquidityRunService.runForBusinessDate());
        return RepeatStatus.FINISHED;
    }
}
