/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.liquidity;

/**
 * Life of a versioned rule set or assumption set: a DRAFT is edited, one version of a code is ACTIVE, and activating a
 * newer version SUPERSEDES it. Active and superseded versions cannot change.
 */
public enum ConfigStatus {

    DRAFT, //
    ACTIVE, //
    SUPERSEDED; //
}
