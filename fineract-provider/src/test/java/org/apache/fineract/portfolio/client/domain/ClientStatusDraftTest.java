/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.junit.jupiter.api.Test;

class ClientStatusDraftTest {

    @Test
    void draftStatusMapsFromIntAndString() {
        assertEquals(ClientStatus.DRAFT, ClientStatus.fromInt(50));
        assertEquals(ClientStatus.DRAFT, ClientStatus.fromString("DRAFT"));
        assertTrue(ClientStatus.DRAFT.isDraft());
        assertFalse(ClientStatus.DRAFT.isPending());
        assertFalse(ClientStatus.PENDING.isDraft());
        assertTrue(ClientStatus.PENDING.isPending());
    }

    @Test
    void draftEnumerationExposesDraftLabel() {
        EnumOptionData option = ClientEnumerations.status(ClientStatus.DRAFT);
        assertEquals(50L, option.getId());
        assertEquals("clientStatusType.draft", option.getCode());
        assertEquals("Draft", option.getValue());
    }

    @Test
    void pendingEnumerationUnchanged() {
        EnumOptionData option = ClientEnumerations.status(ClientStatus.PENDING);
        assertEquals(100L, option.getId());
        assertEquals("clientStatusType.pending", option.getCode());
        assertEquals("Pending", option.getValue());
    }
}
