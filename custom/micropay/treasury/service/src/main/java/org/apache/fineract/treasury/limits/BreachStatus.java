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
 * A breach is OPEN until someone acknowledges it, and stays in the log until a user resolves it with a comment. A value
 * back within the limit does not resolve it: it is marked cleared. An escalation reopens an acknowledged breach.
 */
public enum BreachStatus {

    OPEN, //
    ACKNOWLEDGED, //
    RESOLVED; //

    public boolean canAcknowledge() {
        return this == OPEN;
    }

    public boolean canResolve() {
        return this != RESOLVED;
    }

    public boolean isOpen() {
        return this != RESOLVED;
    }
}
