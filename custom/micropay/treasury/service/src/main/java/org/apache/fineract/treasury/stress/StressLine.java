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
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;

/** A ladder line before and after the shocks, signed, with the labels of the shocks that changed it. */
@Getter
public final class StressLine {

    private final int bucketSeq;
    private final String bucketCode;
    private final LadderSourceCode source;
    private final String lineCode;
    private final Long productId;
    private final String productName;
    private final BigDecimal baseline;
    private BigDecimal stressed;
    private final List<String> shocks = new ArrayList<>();

    public StressLine(final int bucketSeq, final String bucketCode, final LadderSourceCode source, final String lineCode,
            final Long productId, final String productName, final BigDecimal baseline) {
        this.bucketSeq = bucketSeq;
        this.bucketCode = bucketCode;
        this.source = source;
        this.lineCode = lineCode;
        this.productId = productId;
        this.productName = productName;
        this.baseline = baseline;
        this.stressed = baseline;
    }

    void change(final BigDecimal value, final String label) {
        if (value.compareTo(this.stressed) != 0 || this.baseline.signum() == 0) {
            this.stressed = value;
            if (!this.shocks.contains(label)) {
                this.shocks.add(label);
            }
        }
    }

    public boolean isShocked() {
        return !this.shocks.isEmpty();
    }

    public String shockLabels() {
        return String.join("; ", this.shocks);
    }
}
