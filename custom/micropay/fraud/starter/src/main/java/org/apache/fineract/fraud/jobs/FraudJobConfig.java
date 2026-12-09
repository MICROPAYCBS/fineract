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

import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.blacklist.service.BlacklistMaintenanceService;
import org.apache.fineract.infrastructure.jobs.service.jobname.JobNameData;
import org.apache.fineract.infrastructure.jobs.service.jobname.JobNameProvider;
import org.apache.fineract.infrastructure.jobs.service.jobname.SimpleJobNameProvider;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.RunIdIncrementer;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * The nightly blacklist upkeep job: expires ended entries, flags entries due for review and keeps account blocks in
 * line. Each entry is handled in its own transaction by {@link BlacklistMaintenanceService}.
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class FraudJobConfig {

    private final JobRepository jobRepository;
    private final PlatformTransactionManager transactionManager;
    private final BlacklistMaintenanceService maintenanceService;

    @Bean
    public JobNameProvider fraudJobNameProvider() {
        return new SimpleJobNameProvider(
                Arrays.stream(FraudJobName.values()).map(jobName -> new JobNameData(jobName.name(), jobName.toString())).toList());
    }

    @Bean
    protected Step blacklistUpkeepStep() {
        return new StepBuilder(FraudJobName.BLACKLIST_UPKEEP.name(), jobRepository)
                .tasklet(new BlacklistUpkeepTasklet(maintenanceService), transactionManager).build();
    }

    @Bean
    public Job blacklistUpkeepJob() {
        return new JobBuilder(FraudJobName.BLACKLIST_UPKEEP.name(), jobRepository).start(blacklistUpkeepStep())
                .incrementer(new RunIdIncrementer()).build();
    }
}
