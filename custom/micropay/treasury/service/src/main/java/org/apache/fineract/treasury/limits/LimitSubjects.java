/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.limits;

import java.math.BigDecimal;
import org.apache.fineract.treasury.domain.TreasuryLimit;

/** The subject and levels of limits observed on their own scope (ratios, gaps, concentrations). */
final class LimitSubjects {

    private LimitSubjects() {}

    static String label(final TreasuryLimit limit, final EvaluationContext context) {
        return switch (limit.getScopeType()) {
            case OFFICE -> "Office " + limit.getScopeId() + ", " + context.currencyCode();
            case COUNTERPARTY -> "Counterparty " + limit.getScopeId();
            case ACCOUNT -> "Account " + limit.getScopeId();
            default -> "Institution, " + context.currencyCode();
        };
    }

    /** The limit's own scope, with its configured levels. */
    static Observation observe(final TreasuryLimit limit, final EvaluationContext context, final BigDecimal value, final String sourceType,
            final Long sourceId, final String detail) {
        return Observation.of(limit.getScopeType(), limit.getScopeId(), label(limit, context), value, limit.getComparison(),
                limit.getWarningLevel(), limit.getHardLevel(), sourceType, sourceId, detail);
    }

    static Observation unavailable(final TreasuryLimit limit, final EvaluationContext context, final String sourceType, final Long sourceId,
            final String detail) {
        return Observation.unavailable(limit.getScopeType(), limit.getScopeId(), label(limit, context), limit.getComparison(),
                limit.getWarningLevel(), limit.getHardLevel(), sourceType, sourceId, detail);
    }

    static String amount(final BigDecimal value) {
        return value == null ? "none" : value.stripTrailingZeros().toPlainString();
    }
}
