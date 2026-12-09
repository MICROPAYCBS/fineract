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
import org.apache.fineract.treasury.service.TreasuryDealLifecycleService;
import org.apache.fineract.treasury.service.TreasuryDealLifecycleService.RunSummary;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

/**
 * Accrues every settled deal through the closed business day and settles the cash flows due. Deals that cannot be
 * processed (a closed GL period, a missing account) are logged and skipped; the job itself does not fail.
 */
@RequiredArgsConstructor
public class TreasuryAccrualTasklet implements Tasklet {

    private final TreasuryDealLifecycleService lifecycleService;

    @Override
    public RepeatStatus execute(final StepContribution contribution, final ChunkContext chunkContext) {
        final RunSummary summary = this.lifecycleService.runForClosedDay();
        contribution.incrementWriteCount(summary.accrued() + summary.cashflowsSettled());
        return RepeatStatus.FINISHED;
    }
}
