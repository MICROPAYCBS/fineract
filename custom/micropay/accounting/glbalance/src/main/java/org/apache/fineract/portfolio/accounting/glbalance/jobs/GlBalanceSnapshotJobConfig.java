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
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.RunIdIncrementer;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
@RequiredArgsConstructor
public class GlBalanceSnapshotJobConfig {

    private final JobRepository jobRepository;
    private final PlatformTransactionManager transactionManager;
    private final GlBalanceSnapshotWritePlatformService glBalanceSnapshotWritePlatformService;

    @Bean
    protected Step glBalanceSnapshotUpdateStep() {
        return new StepBuilder(GlBalanceSnapshotJobName.UPDATE_GL_BALANCE_SNAPSHOTS.name(), jobRepository)
                .tasklet(glBalanceSnapshotUpdateTasklet(), transactionManager).build();
    }

    @Bean
    public Job updateGlBalanceSnapshotsJob() {
        return new JobBuilder(GlBalanceSnapshotJobName.UPDATE_GL_BALANCE_SNAPSHOTS.name(), jobRepository)
                .start(glBalanceSnapshotUpdateStep()).incrementer(new RunIdIncrementer()).build();
    }

    @Bean
    protected Step glBalanceSnapshotBackfillStep() {
        return new StepBuilder(GlBalanceSnapshotJobName.GL_BALANCE_SNAPSHOT_BACKFILL.name(), jobRepository)
                .tasklet(glBalanceSnapshotBackfillTasklet(), transactionManager).build();
    }

    @Bean
    public Job glBalanceSnapshotBackfillJob() {
        return new JobBuilder(GlBalanceSnapshotJobName.GL_BALANCE_SNAPSHOT_BACKFILL.name(), jobRepository)
                .start(glBalanceSnapshotBackfillStep()).incrementer(new RunIdIncrementer()).build();
    }

    @Bean
    public GlBalanceSnapshotUpdateTasklet glBalanceSnapshotUpdateTasklet() {
        return new GlBalanceSnapshotUpdateTasklet(glBalanceSnapshotWritePlatformService);
    }

    @Bean
    public GlBalanceSnapshotBackfillTasklet glBalanceSnapshotBackfillTasklet() {
        return new GlBalanceSnapshotBackfillTasklet(glBalanceSnapshotWritePlatformService);
    }
}
