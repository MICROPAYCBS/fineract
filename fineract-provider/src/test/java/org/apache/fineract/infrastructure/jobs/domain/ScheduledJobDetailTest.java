/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

// Upstream removed ScheduledJobDetail.update(JsonCommand) (FINERACT-3166). The scheduler write service now skips an
// omitted description and calls updateDescription for a given one.
class ScheduledJobDetailTest {

    @Test
    void updateDescriptionChangesDescription() {
        final ScheduledJobDetail job = new ScheduledJobDetail().setDescription("Original description");

        job.updateDescription("Credits earned interest to savings balances.");

        assertEquals("Credits earned interest to savings balances.", job.getDescription());
    }

    @Test
    void updateDescriptionClearsDescriptionWhenEmpty() {
        final ScheduledJobDetail job = new ScheduledJobDetail().setDescription("Original description");

        job.updateDescription("");

        assertNull(job.getDescription());
    }
}
