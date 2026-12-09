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

/**
 * What an observation does to the breach log for its limit and subject, given the breach still open for them (OPEN or
 * ACKNOWLEDGED), if any.
 *
 * <ul>
 * <li>CREATED: no open breach, the value crosses a level: a new breach.</li>
 * <li>REPEATED: an open breach at the same or a higher level: it is seen again (last seen, occurrences).</li>
 * <li>ESCALATED: an open WARNING breach and the value now crosses the hard level: the breach is upgraded to HARD.</li>
 * <li>CLEARED: an open breach and the value is back within the levels: the breach is marked cleared, not resolved.</li>
 * <li>NONE: no open breach and no level crossed.</li>
 * </ul>
 */
public enum BreachAction {

    NONE, //
    CREATED, //
    REPEATED, //
    ESCALATED, //
    CLEARED; //

    public static BreachAction decide(final LimitLevel openLevel, final LimitLevel observed) {
        if (observed == null) {
            return openLevel == null ? NONE : CLEARED;
        }
        if (openLevel == null) {
            return CREATED;
        }
        return observed.isAbove(openLevel) ? ESCALATED : REPEATED;
    }

    /** New and escalated breaches are notified. */
    public boolean notifies() {
        return this == CREATED || this == ESCALATED;
    }
}
