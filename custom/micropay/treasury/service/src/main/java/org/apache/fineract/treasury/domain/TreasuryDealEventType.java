/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.domain;

/**
 * What happened to a deal, as kept in {@code m_treasury_deal_event}.
 */
public enum TreasuryDealEventType {

    CAPTURED, //
    UPDATED, //
    LIMIT_WARNING, //
    LIMIT_EXCEEDED, //
    APPROVED, //
    REJECTED, //
    CONFIRMED, //
    CANCELLED, //
    SETTLED, //
    CASHFLOW_SETTLED, //
    CASHFLOW_PARTIAL, //
    CASHFLOW_BREACH, //
    ACCRUAL_SKIPPED, //
    MATURED, //
    TERMINATED, //
    ROLLED_OVER, //
    PLEDGED, //
    PLEDGE_RELEASED, //
    REVALUED, //
    STALE_PRICE, //
    FAIR_VALUE_RELEASED, //
    ECL_STAGE_CHANGED, //
    ECL_CALCULATED, //
    ECL_SKIPPED, //
    ECL_RELEASED; //
}
