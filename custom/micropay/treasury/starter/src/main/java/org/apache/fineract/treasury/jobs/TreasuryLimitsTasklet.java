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
import org.apache.fineract.treasury.service.TreasuryLimitEngine;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

/**
 * Evaluates every active limit for the business date in every organisation currency, for the institution and each
 * office with a limit, against that date's latest ladder and ratios runs. A scope that fails is logged; the job does
 * not fail.
 */
@RequiredArgsConstructor
public class TreasuryLimitsTasklet implements Tasklet {

    private final TreasuryLimitEngine limitEngine;

    @Override
    public RepeatStatus execute(final StepContribution contribution, final ChunkContext chunkContext) {
        contribution.incrementWriteCount(this.limitEngine.evaluateBusinessDate());
        return RepeatStatus.FINISHED;
    }
}
