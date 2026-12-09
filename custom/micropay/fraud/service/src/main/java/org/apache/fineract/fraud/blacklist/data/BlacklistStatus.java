/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.blacklist.data;

/**
 * Status of a client blacklist entry. PENDING_REVIEW entries are past their review date and still block until someone
 * reviews them; REMOVED entries no longer apply.
 */
public enum BlacklistStatus {

    ACTIVE, PENDING_REVIEW, REMOVED;

    public boolean isOpen() {
        return this != REMOVED;
    }
}
