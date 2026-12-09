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
import org.apache.fineract.fraud.riskscore.service.RiskScoreMaintenanceService;
import org.apache.fineract.fraud.riskscore.service.RiskScoreMaintenanceService.RunSummary;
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
 * The nightly Client Risk Scoring job (RiskScoreMaintenanceService).
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class RiskScoreJobConfig {

    public static final String JOB_NAME = "CLIENT_RISK_SCORING";
    public static final String JOB_DISPLAY_NAME = "Client Risk Scoring";

    private final JobRepository jobRepository;
    private final PlatformTransactionManager transactionManager;
    private final RiskScoreMaintenanceService maintenanceService;

    @Bean
    public JobNameProvider riskScoreJobNameProvider() {
        return new SimpleJobNameProvider(List.of(new JobNameData(JOB_NAME, JOB_DISPLAY_NAME)));
    }

    @Bean
    protected Step clientRiskScoringStep() {
        return new StepBuilder(JOB_NAME, jobRepository).tasklet((contribution, chunkContext) -> {
            final RunSummary summary = maintenanceService.run();
            contribution.incrementWriteCount(summary.scored() + summary.expiredOverrides());
            contribution.incrementWriteSkipCount(summary.failed());
            return RepeatStatus.FINISHED;
        }, transactionManager).build();
    }

    @Bean
    public Job clientRiskScoringJob() {
        return new JobBuilder(JOB_NAME, jobRepository).start(clientRiskScoringStep()).incrementer(new RunIdIncrementer()).build();
    }
}
