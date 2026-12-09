/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.jobs;

/**
 * Job names contributed by the treasury module, registered through {@link TreasuryJobConfig} instead of extending
 * Fineract's {@code JobName} enum.
 */
public enum TreasuryJobName {

    TREASURY_POSITION_SNAPSHOT("Treasury Position Snapshot"), //
    TREASURY_ACCRUAL("Treasury Accrual"), //
    TREASURY_VALUATION("Treasury Valuation"), //
    TREASURY_ECL("Treasury ECL"), //
    TREASURY_LIQUIDITY_RUN("Treasury Liquidity Run"), //
    TREASURY_LIMITS("Treasury Limits"), //
    TREASURY_FX_REVALUATION("Treasury FX Revaluation"), //
    TREASURY_TRUST_RECONCILIATION("Treasury Trust Reconciliation"); //

    private final String name;

    TreasuryJobName(final String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return this.name;
    }
}
