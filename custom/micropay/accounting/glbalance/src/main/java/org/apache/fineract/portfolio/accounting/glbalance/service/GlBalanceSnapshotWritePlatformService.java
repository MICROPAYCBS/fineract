/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glbalance.service;

public interface GlBalanceSnapshotWritePlatformService {

    /**
     * Populate historical month-end MONTHLY snapshots and recent DAILY snapshots up to the day before business date.
     */
    int backfillSnapshots(Long jobExecutionId);

    /**
     * Extend DAILY snapshots through the day before business date and seal completed month-end MONTHLY rows.
     */
    int updateSnapshotsIncrementally(Long jobExecutionId);
}
