/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.domain;

/**
 * Lifecycle of a scorecard version. Only a DRAFT may be edited; activating a version retires the previously ACTIVE
 * version with the same code, so decisions always point at an immutable version.
 */
public enum ScorecardStatus {
    DRAFT, ACTIVE, RETIRED
}
