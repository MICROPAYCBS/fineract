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
 * How scoring applies to a loan product. ADVISORY records decisions without blocking anything, so a tenant can watch a
 * new scorecard before enforcing it. ENFORCED rolls back an approval whose decision is DECLINE.
 */
public enum ScoringMode {
    OFF, ADVISORY, ENFORCED
}
