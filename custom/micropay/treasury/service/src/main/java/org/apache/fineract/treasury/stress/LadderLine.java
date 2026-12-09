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

/** A stored ladder line (not a bucket total), signed: inflows positive, outflows negative. */
public record LadderLine(int bucketSeq, String bucketCode, LadderSourceCode source, String lineCode, Long productId, String productName,
        BigDecimal contractual, BigDecimal behavioural) {

    public BigDecimal total() {
        return this.contractual.add(this.behavioural);
    }
}
