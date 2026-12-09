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
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.jobs.sequence.data.JobSequenceData;
import org.apache.fineract.infrastructure.jobs.sequence.data.JobSequenceRunData;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequence;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRepository;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRun;
import org.apache.fineract.infrastructure.jobs.sequence.domain.JobSequenceRunRepository;
import org.apache.fineract.infrastructure.jobs.sequence.exception.JobSequenceNotFoundException;
import org.apache.fineract.infrastructure.jobs.sequence.exception.JobSequenceRunNotFoundException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobSequenceReadPlatformServiceImpl implements JobSequenceReadPlatformService {

    public static final String RESOURCE_NAME = "JOBSEQUENCE";

    private final PlatformSecurityContext context;
    private final JobSequenceRepository jobSequenceRepository;
    private final JobSequenceRunRepository jobSequenceRunRepository;

    @Override
    public List<JobSequenceData> retrieveAll() {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME);
        return this.jobSequenceRepository.findAll().stream() //
                .sorted(Comparator.comparing(JobSequence::getName, String.CASE_INSENSITIVE_ORDER)) //
                .map(sequence -> this.jobSequenceRepository.findByIdWithSteps(sequence.getId()).orElse(sequence)) //
                .map(JobSequenceMapper::toData) //
                .collect(Collectors.toList());
    }

    @Override
    public JobSequenceData retrieveOne(final Long sequenceId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME);
        final JobSequence sequence = this.jobSequenceRepository.findByIdWithSteps(sequenceId)
                .orElseThrow(() -> new JobSequenceNotFoundException(sequenceId));
        return JobSequenceMapper.toData(sequence);
    }

    @Override
    public List<JobSequenceRunData> retrieveRuns(final Long sequenceId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME);
        if (!this.jobSequenceRepository.existsById(sequenceId)) {
            throw new JobSequenceNotFoundException(sequenceId);
        }
        return this.jobSequenceRunRepository.findBySequenceIdOrderByStartedAtDesc(sequenceId).stream() //
                .map(run -> this.jobSequenceRunRepository.findByIdWithSteps(run.getId()).orElse(run)) //
                .map(JobSequenceMapper::toRunData) //
                .collect(Collectors.toList());
    }

    @Override
    public JobSequenceRunData retrieveRun(final Long sequenceId, final Long runId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME);
        if (!this.jobSequenceRepository.existsById(sequenceId)) {
            throw new JobSequenceNotFoundException(sequenceId);
        }
        final JobSequenceRun run = this.jobSequenceRunRepository.findByIdWithSteps(runId)
                .orElseThrow(() -> new JobSequenceRunNotFoundException(runId));
        if (!sequenceId.equals(run.getSequence().getId())) {
            throw new JobSequenceRunNotFoundException(runId);
        }
        return JobSequenceMapper.toRunData(run);
    }
}
