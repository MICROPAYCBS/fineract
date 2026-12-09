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

public interface JobSequenceExecutionService {

    /**
     * Creates a RUNNING run and starts asynchronous execution. Returns the run id.
     */
    Long startExecution(Long sequenceId, Long triggeredByUserId);

    /**
     * Executes all enabled steps for an existing run (used by async worker and tests).
     */
    void executeRun(Long runId);

    /**
     * Closes RUNNING runs of the sequence whose worker stopped reporting progress (its server restarted or crashed) as
     * FAILED, with a reason the user can read on the run.
     */
    void closeInterruptedRuns(Long sequenceId);
}
