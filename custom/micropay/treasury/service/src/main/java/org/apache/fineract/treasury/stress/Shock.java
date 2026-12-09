/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.stress;

import java.math.BigDecimal;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;

/**
 * A shock of a scenario. Lines are matched by ladder source and, when set, line code, product and bucket (all buckets
 * otherwise), and side.
 *
 * @param factor
 *            percent: the multiplier (MULTIPLY), the share of the balance (ADD_OUTFLOW_PCT_OF_BALANCE), the further
 *            haircut (HAIRCUT_LIQUID_ASSET)
 */
public record Shock(ShockType type, String label, LadderSourceCode source, String lineCode, Long productId, String bucketCode,
        ShockSide side, BigDecimal factor, String assetClass, FundingSourceType fundingSourceType, Long fundingLineId) {

    boolean matches(final LadderLine line, final BigDecimal signed, final boolean anyBucket) {
        return line.source() == this.source && (this.lineCode == null || this.lineCode.equals(line.lineCode()))
                && (this.productId == null || this.productId.equals(line.productId()))
                && (anyBucket || this.bucketCode == null || this.bucketCode.equals(line.bucketCode()))
                && (this.side == null ? ShockSide.BOTH : this.side).matches(signed);
    }
}
