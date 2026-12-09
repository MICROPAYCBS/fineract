/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One money movement on a savings or loan account, normalised from Fineract's Avro payloads.
 *
 * @param eventKey
 *            Fineract's idempotency key, used to process each event once
 * @param clientId
 *            the account owner when the payload names it (transfers), otherwise null until resolved
 * @param occurredAt
 *            when Fineract raised the event (UTC)
 * @param channel
 *            the payment type name, for example "Mobile Money", when Fineract has one
 */
public record TransactionEvent(String tenantId, String eventKey, String eventType, TransactionKind kind, AccountType accountType,
        Long accountId, Long clientId, Long transactionId, BigDecimal amount, String currency, Instant occurredAt, LocalDate businessDate,
        String channel, boolean transfer) implements FineractEvent {

    public TransactionEvent withClientId(Long newClientId) {
        return new TransactionEvent(tenantId, eventKey, eventType, kind, accountType, accountId, newClientId, transactionId, amount,
                currency, occurredAt, businessDate, channel, transfer);
    }
}
