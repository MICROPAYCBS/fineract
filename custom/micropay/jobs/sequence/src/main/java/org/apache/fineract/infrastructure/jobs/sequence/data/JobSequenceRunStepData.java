/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.sequence.data;

import java.time.OffsetDateTime;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class JobSequenceRunStepData {

    private final Long id;
    private final Integer stepOrder;
    private final String stepType;
    private final String jobShortName;
    private final String operationCode;
    private final String status;
    private final OffsetDateTime startedAt;
    private final OffsetDateTime finishedAt;
    private final Long schedulerJobId;
    private final String errorMessage;
}
