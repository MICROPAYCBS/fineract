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
import org.apache.fineract.treasury.service.TreasuryValuationService;
import org.apache.fineract.treasury.service.TreasuryValuationService.RunSummary;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

/**
 * Revalues bills and bonds at fair value as at the end of the closed business day, after the accrual. Holdings without
 * a current price are skipped with a STALE_PRICE event; the job itself does not fail.
 */
@RequiredArgsConstructor
public class TreasuryValuationTasklet implements Tasklet {

    private final TreasuryValuationService valuationService;

    @Override
    public RepeatStatus execute(final StepContribution contribution, final ChunkContext chunkContext) {
        final RunSummary summary = this.valuationService.runForClosedDay();
        contribution.incrementWriteCount(summary.revalued());
        return RepeatStatus.FINISHED;
    }
}
