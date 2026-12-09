/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.repricing;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.treasury.liquidity.AssumptionType;
import org.apache.fineract.treasury.liquidity.Assumptions;
import org.apache.fineract.treasury.liquidity.LadderContext;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;

/**
 * A balance spread over buckets by the {@code REPRICING_DIST} rows of its source and product (or the general ones):
 * each row's rate of the balance reprices in its bucket; what the rows leave goes to the {@code rest} rate type, in the
 * first bucket unless it is NON_SENSITIVE.
 */
public final class RepricingDistribution {

    private RepricingDistribution() {}

    public static List<RepricingPosition> spread(final LadderContext context, final LadderSourceCode source, final String lineCode,
            final Long productId, final String productName, final RepricingSide side, final RateType rateType, final RateType rest,
            final BigDecimal balance) {
        final List<RepricingPosition> positions = new ArrayList<>();
        BigDecimal left = balance;
        for (final Assumptions.Row row : context.assumptions().rows(AssumptionType.REPRICING_DIST, source, productId)) {
            if (context.buckets().stream().noneMatch(b -> b.code().equals(row.bucketCode()))) {
                context.warnings().add("REPRICING_DIST bucket " + row.bucketCode() + " is not a bucket of the rule set");
                continue;
            }
            final BigDecimal share = context.percent(balance, row.rate());
            positions.add(new RepricingPosition(source, lineCode, productId, productName, side, rateType, null, row.bucketCode(), share));
            left = left.subtract(share);
        }
        if (left.signum() != 0) {
            positions.add(new RepricingPosition(source, lineCode, productId, productName, side, rest, null,
                    rest.isSensitive() ? context.first().code() : null, left));
        }
        return positions;
    }
}
