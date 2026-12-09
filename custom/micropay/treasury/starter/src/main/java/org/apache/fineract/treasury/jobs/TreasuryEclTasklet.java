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
import org.apache.fineract.treasury.service.TreasuryEclService;
import org.apache.fineract.treasury.service.TreasuryEclService.RunSummary;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

/**
 * Recalculates the expected credit loss of every settled holding at amortised cost or FVOCI as at the closed business
 * day. Holdings without parameters are skipped with an ECL_SKIPPED event; the job itself does not fail.
 */
@RequiredArgsConstructor
public class TreasuryEclTasklet implements Tasklet {

    private final TreasuryEclService eclService;

    @Override
    public RepeatStatus execute(final StepContribution contribution, final ChunkContext chunkContext) {
        final RunSummary summary = this.eclService.runForClosedDay();
        contribution.incrementWriteCount(summary.calculated());
        return RepeatStatus.FINISHED;
    }
}
