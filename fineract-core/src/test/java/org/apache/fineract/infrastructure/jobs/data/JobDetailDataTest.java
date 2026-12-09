/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class JobDetailDataTest {

    @Test
    void constructorStoresDescription() {
        final JobDetailData data = new JobDetailData(6L, "Post Interest For Savings", "SA_PINT",
                "Credits earned interest to active savings balances.", null, null, "0 0 0 1/1 * ? *", true, false, null, null, null, null,
                null, null, null);

        assertEquals(6L, data.getJobId());
        assertEquals("Post Interest For Savings", data.getDisplayName());
        assertEquals("SA_PINT", data.getShortName());
        assertEquals("Credits earned interest to active savings balances.", data.getDescription());
    }

    @Test
    void constructorAllowsNullDescription() {
        final JobDetailData data = new JobDetailData(1L, "Loan COB", "LA_ECOB", null, null, null, "0 0 0 * * ?", false, false, null, null,
                null, null, null, null, null);

        assertNull(data.getDescription());
    }
}
