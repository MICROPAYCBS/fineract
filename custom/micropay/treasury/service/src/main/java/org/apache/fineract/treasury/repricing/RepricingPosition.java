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
import java.time.LocalDate;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;

/**
 * Principal outstanding that reprices on a date: in the bucket of {@code bucketCode} when given (distributions), else
 * of {@code repricingDate} (the first bucket when null or past). NON_SENSITIVE positions are in no bucket.
 */
public record RepricingPosition(LadderSourceCode source, String lineCode, Long productId, String productName, RepricingSide side,
        RateType rateType, LocalDate repricingDate, String bucketCode, BigDecimal amount) {
}
