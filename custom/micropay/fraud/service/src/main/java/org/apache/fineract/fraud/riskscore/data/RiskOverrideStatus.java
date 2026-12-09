/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.data;

/**
 * PENDING until a second user approves (ACTIVE) or rejects it; an ACTIVE override ends as REMOVED, EXPIRED or, when a
 * newer one is approved, SUPERSEDED.
 */
public enum RiskOverrideStatus {
    PENDING, ACTIVE, REJECTED, REMOVED, EXPIRED, SUPERSEDED
}
