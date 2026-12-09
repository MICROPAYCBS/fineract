/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.jobs;

import com.micropay.fineract.privacy.PrivacyConstants;
import com.micropay.fineract.privacy.erasure.ClientErasureService;
import com.micropay.fineract.privacy.erasure.ClientErasureService.RunSummary;
import java.util.List;
import lombok.RequiredArgsConstructor;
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
 * The nightly Privacy Retention job: lists closed customers whose retention period has ended in the erasure queue and
 * retries pending fraud engine scrubs. It never erases anyone.
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(value = PrivacyConstants.MODULE_ENABLED_PROPERTY, havingValue = "true", matchIfMissing = true)
public class PrivacyRetentionJobConfig {

    public static final String JOB_NAME = "PRIVACY_RETENTION";
    public static final String JOB_DISPLAY_NAME = "Privacy Retention";

    private final JobRepository jobRepository;
    private final PlatformTransactionManager transactionManager;
    private final ClientErasureService erasureService;

    @Bean
    public JobNameProvider privacyRetentionJobNameProvider() {
        return new SimpleJobNameProvider(List.of(new JobNameData(JOB_NAME, JOB_DISPLAY_NAME)));
    }

    @Bean
    protected Step privacyRetentionStep() {
        return new StepBuilder(JOB_NAME, jobRepository).tasklet((contribution, chunkContext) -> {
            final RunSummary summary = erasureService.runRetention();
            contribution.incrementWriteCount(summary.queued() + summary.scrubbed());
            contribution.incrementWriteSkipCount(summary.scrubFailed());
            return RepeatStatus.FINISHED;
        }, transactionManager).build();
    }

    @Bean
    public Job privacyRetentionJob() {
        return new JobBuilder(JOB_NAME, jobRepository).start(privacyRetentionStep()).incrementer(new RunIdIncrementer()).build();
    }
}
