/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
