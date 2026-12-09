/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.data;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TreasuryFloatRequestData(Long id, Long agentFloatId, Long clientId, Long savingsAccountId, String requestType,
        BigDecimal amount, String status, Long requestedBy, Long approvedBy, LocalDate approvedOnDate, Long executedBy,
        LocalDate executedOnDate, Long savingsTransactionId, Long cancelledBy, LocalDate cancelledOnDate, String note, Long reversedBy,
        LocalDate reversedOnDate, String reversalReason) {
}
