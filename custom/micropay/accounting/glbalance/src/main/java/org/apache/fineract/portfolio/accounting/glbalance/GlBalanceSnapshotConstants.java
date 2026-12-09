/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glbalance;

/**
 * Micropay GL balance snapshot grain and policy constants.
 *
 * <p>
 * Sparse rows: only non-zero closing balances are persisted. Department {@link #UNASSIGNED_DEPARTMENT_ID} maps journal
 * lines with {@code department_id IS NULL}. {@code gl_code} is not denormalized; join {@code acc_gl_account} at read
 * time. Base currency equals foreign when {@code currency_code} matches the organisation currency; cross-currency base
 * translation uses entry-date amounts until a dedicated FX policy is introduced.
 * </p>
 */
public final class GlBalanceSnapshotConstants {

    public static final String TABLE_NAME = "m_gl_balance_snapshot";
    public static final String TRACKING_TABLE_NAME = "m_gl_balance_snapshot_tracking";

    /** Sentinel for journal lines with {@code department_id IS NULL}. Not an FK to {@code m_department}. */
    public static final long UNASSIGNED_DEPARTMENT_ID = 0L;

    public static final String GRANULARITY_DAILY = "DAILY";
    public static final String GRANULARITY_MONTHLY = "MONTHLY";

    /** Daily snapshots are retained for the most recent N calendar days; older history uses month-end snapshots. */
    public static final int DAILY_RETENTION_DAYS = 90;

    public static final String CONFIG_DAILY_RETENTION_DAYS = "gl-balance-snapshot-daily-retention-days";

    private GlBalanceSnapshotConstants() {}
}
