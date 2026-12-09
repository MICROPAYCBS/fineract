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

import java.util.Arrays;
import org.apache.fineract.infrastructure.jobs.service.jobname.JobNameData;
import org.apache.fineract.infrastructure.jobs.service.jobname.JobNameProvider;
import org.apache.fineract.infrastructure.jobs.service.jobname.SimpleJobNameProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GlBalanceSnapshotJobNameConfig {

    @Bean
    public JobNameProvider glBalanceSnapshotJobNameProvider() {
        return new SimpleJobNameProvider(Arrays.stream(GlBalanceSnapshotJobName.values())
                .map(jobName -> new JobNameData(jobName.name(), jobName.toString())).toList());
    }
}
