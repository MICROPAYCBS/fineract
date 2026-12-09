/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.limits;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** De-duplication, escalation and clearing, and the breach state machine. */
class BreachActionTest {

    @Test
    void anObservationAgainstTheOpenBreach() {
        assertEquals(BreachAction.NONE, BreachAction.decide(null, null));
        assertEquals(BreachAction.CREATED, BreachAction.decide(null, LimitLevel.WARNING));
        assertEquals(BreachAction.CREATED, BreachAction.decide(null, LimitLevel.HARD));
        assertEquals(BreachAction.REPEATED, BreachAction.decide(LimitLevel.WARNING, LimitLevel.WARNING));
        assertEquals(BreachAction.REPEATED, BreachAction.decide(LimitLevel.HARD, LimitLevel.HARD));
        assertEquals(BreachAction.REPEATED, BreachAction.decide(LimitLevel.HARD, LimitLevel.WARNING), "never downgraded");
        assertEquals(BreachAction.ESCALATED, BreachAction.decide(LimitLevel.WARNING, LimitLevel.HARD));
        assertEquals(BreachAction.CLEARED, BreachAction.decide(LimitLevel.HARD, null));
        assertEquals(BreachAction.CLEARED, BreachAction.decide(LimitLevel.WARNING, null));
    }

    @Test
    void newAndEscalatedBreachesNotify() {
        assertTrue(BreachAction.CREATED.notifies());
        assertTrue(BreachAction.ESCALATED.notifies());
        assertFalse(BreachAction.REPEATED.notifies());
        assertFalse(BreachAction.CLEARED.notifies());
        assertFalse(BreachAction.NONE.notifies());
    }

    @Test
    void openAcknowledgedResolved() {
        assertTrue(BreachStatus.OPEN.canAcknowledge());
        assertFalse(BreachStatus.ACKNOWLEDGED.canAcknowledge());
        assertFalse(BreachStatus.RESOLVED.canAcknowledge());
        assertTrue(BreachStatus.OPEN.canResolve());
        assertTrue(BreachStatus.ACKNOWLEDGED.canResolve());
        assertFalse(BreachStatus.RESOLVED.canResolve());
        assertTrue(BreachStatus.ACKNOWLEDGED.isOpen());
        assertFalse(BreachStatus.RESOLVED.isOpen());
    }
}
