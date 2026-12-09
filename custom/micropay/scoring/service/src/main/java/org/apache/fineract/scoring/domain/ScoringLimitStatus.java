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
 * ACTIVE until the next run for the same client and policy replaces it (SUPERSEDED). An ACTIVE limit still only applies
 * between its valid-from and valid-to dates.
 */
public enum ScoringLimitStatus {
    ACTIVE, SUPERSEDED
}
