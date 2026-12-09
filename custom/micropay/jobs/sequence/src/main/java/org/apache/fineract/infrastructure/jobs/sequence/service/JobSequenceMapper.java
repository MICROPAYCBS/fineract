/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.sequence.service;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.fineract.infrastructure.jobs.sequence.data.JobSequenceData;
import org.apache.fineract.infrastructure.jobs.sequence.data.JobSequenceRunData;
import org.apache.fineract.infrastructure.jobs.sequence.data.JobSequenceRunStepData;
import org.apache.fineract.infrastructure.jobs.sequence.data.JobSequenceStepData;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequence;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRun;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunStep;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceStep;

public final class JobSequenceMapper {

    private JobSequenceMapper() {}

    public static JobSequenceData toData(final JobSequence sequence) {
        final List<JobSequenceStepData> steps = sequence.getSteps().stream() //
                .sorted(Comparator.comparingInt(JobSequenceStep::getStepOrder)) //
                .map(JobSequenceMapper::toStepData) //
                .collect(Collectors.toList());
        return JobSequenceData.builder() //
                .id(sequence.getId()) //
                .name(sequence.getName()) //
                .description(sequence.getDescription()) //
                .active(sequence.isActive()) //
                .steps(steps) //
                .build();
    }

    public static JobSequenceStepData toStepData(final JobSequenceStep step) {
        return JobSequenceStepData.builder() //
                .id(step.getId()) //
                .stepOrder(step.getStepOrder()) //
                .stepType(step.getStepType().name()) //
                .jobShortName(step.getJobShortName()) //
                .operationCode(step.getOperationCode()) //
                .enabled(step.isEnabled()) //
                .stopOnFailure(step.isStopOnFailure()) //
                .build();
    }

    public static JobSequenceRunData toRunData(final JobSequenceRun run) {
        final List<JobSequenceRunStepData> steps = run.getSteps().stream() //
                .sorted(Comparator.comparingInt(JobSequenceRunStep::getStepOrder)) //
                .map(JobSequenceMapper::toRunStepData) //
                .collect(Collectors.toList());
        return JobSequenceRunData.builder() //
                .id(run.getId()) //
                .sequenceId(run.getSequence().getId()) //
                .sequenceName(run.getSequence().getName()) //
                .triggeredByUserId(run.getTriggeredByUserId()) //
                .status(run.getStatus().name()) //
                .startedAt(run.getStartedAt()) //
                .finishedAt(run.getFinishedAt()) //
                .errorMessage(run.getErrorMessage()) //
                .steps(steps) //
                .build();
    }

    public static JobSequenceRunStepData toRunStepData(final JobSequenceRunStep step) {
        return JobSequenceRunStepData.builder() //
                .id(step.getId()) //
                .stepOrder(step.getStepOrder()) //
                .stepType(step.getStepType().name()) //
                .jobShortName(step.getJobShortName()) //
                .operationCode(step.getOperationCode()) //
                .status(step.getStatus().name()) //
                .startedAt(step.getStartedAt()) //
                .finishedAt(step.getFinishedAt()) //
                .schedulerJobId(step.getSchedulerJobId()) //
                .errorMessage(step.getErrorMessage()) //
                .build();
    }
}
