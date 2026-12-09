/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A client's pre-approved limit under one policy. {@code used} is the outstanding and approved principal on the
 * policy's product; {@code current} is false once the limit has passed its valid-to date.
 */
public record ScoringClientLimitData(Long id, Long clientId, Long policyId, String policyCode, Long loanProductId, BigDecimal amount,
        BigDecimal used, BigDecimal available, String grade, Long decisionId, LocalDate validFrom, LocalDate validTo, boolean current) {
}
