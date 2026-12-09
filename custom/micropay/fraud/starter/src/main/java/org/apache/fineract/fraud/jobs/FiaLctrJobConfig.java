/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.jobs;

import static org.apache.fineract.fraud.hold.service.FraudHoldConstants.MODULE_ENABLED_PROPERTY;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.fia.service.FiaLctrService;
import org.apache.fineract.infrastructure.jobs.service.jobname.JobNameData;
import org.apache.fineract.infrastructure.jobs.service.jobname.JobNameProvider;
import org.apache.fineract.infrastructure.jobs.service.jobname.SimpleJobNameProvider;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.RunIdIncrementer;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * The nightly FIA Large Cash Transactions job: builds the large cash transaction report of the previous business day's
 * period (FiaLctrService).
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class FiaLctrJobConfig {

    public static final String JOB_NAME = "FIA_LARGE_CASH_TRANSACTIONS";
    public static final String JOB_DISPLAY_NAME = "FIA Large Cash Transactions";

    private final JobRepository jobRepository;
    private final PlatformTransactionManager transactionManager;
    private final FiaLctrService lctrService;

    @Bean
    public JobNameProvider fiaLctrJobNameProvider() {
        return new SimpleJobNameProvider(List.of(new JobNameData(JOB_NAME, JOB_DISPLAY_NAME)));
    }

    @Bean
    protected Step fiaLargeCashTransactionsStep() {
        return new StepBuilder(JOB_NAME, jobRepository).tasklet((contribution, chunkContext) -> {
            final FiaLctrService.RunResult result = lctrService.runForPreviousBusinessDay();
            contribution.incrementWriteCount(result.lines());
            return RepeatStatus.FINISHED;
        }, transactionManager).build();
    }

    @Bean
    public Job fiaLargeCashTransactionsJob() {
        return new JobBuilder(JOB_NAME, jobRepository).start(fiaLargeCashTransactionsStep()).incrementer(new RunIdIncrementer()).build();
    }
}
