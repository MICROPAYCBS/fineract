/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.sequence.serialization;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetailRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JobSequenceCommandFromApiJsonDeserializerTest {

    @Mock
    private ScheduledJobDetailRepository scheduledJobDetailRepository;

    private JobSequenceCommandFromApiJsonDeserializer deserializer;

    @BeforeEach
    void setUp() {
        this.deserializer = new JobSequenceCommandFromApiJsonDeserializer(new FromJsonHelper(), this.scheduledJobDetailRepository);
    }

    @Test
    void rejectsUnknownSchedulerJobShortName() {
        when(this.scheduledJobDetailRepository.existsByShortName("NOPE")).thenReturn(false);
        final String json = """
                {
                  "name": "CUSTOM",
                  "steps": [
                    { "stepOrder": 1, "stepType": "SCHEDULER_JOB", "jobShortName": "NOPE" }
                  ]
                }
                """;
        assertThatThrownBy(() -> this.deserializer.validateAndParse(json)).isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void rejectsUnknownOperation() {
        final String json = """
                {
                  "name": "CUSTOM",
                  "steps": [
                    { "stepOrder": 1, "stepType": "OPERATION", "operationCode": "NOT_A_REAL_OP" }
                  ]
                }
                """;
        assertThatThrownBy(() -> this.deserializer.validateAndParse(json)).isInstanceOf(PlatformApiDataValidationException.class);
    }
}
