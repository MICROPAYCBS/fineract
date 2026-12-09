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

/**
 * A transfer with both accounts. {@code daysInTransit} is set while the transfer is SENT: business date less send date.
 */
public record TreasuryTransferData(Long id, Long fromAccountId, String fromAccountCode, Long fromOfficeId, Long toAccountId,
        String toAccountCode, Long toOfficeId, BigDecimal amount, String currencyCode, LocalDate transferDate, String reference,
        String description, String status, Long requestedBy, Long approvedBy, LocalDate approvedOnDate, Long sentBy, LocalDate sentOnDate,
        String sendTransactionId, Long receivedBy, LocalDate receivedOnDate, String receiveTransactionId, Long cancelledBy,
        LocalDate cancelledOnDate, String note, Long reversedBy, LocalDate reversedOnDate, String reversalReason, Long daysInTransit) {
}
