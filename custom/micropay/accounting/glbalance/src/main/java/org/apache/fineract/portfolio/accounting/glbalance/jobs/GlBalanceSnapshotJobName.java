/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glbalance.jobs;

/**
 * Job names contributed by the Micropay GL balance snapshot module. Registered with the scheduler through
 * {@link GlBalanceSnapshotJobNameConfig} instead of extending Fineract's {@code JobName} enum.
 */
public enum GlBalanceSnapshotJobName {

    UPDATE_GL_BALANCE_SNAPSHOTS("Update GL Balance Snapshots"), //
    GL_BALANCE_SNAPSHOT_BACKFILL("GL Balance Snapshot Backfill"); //

    private final String name;

    GlBalanceSnapshotJobName(final String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return this.name;
    }
}
