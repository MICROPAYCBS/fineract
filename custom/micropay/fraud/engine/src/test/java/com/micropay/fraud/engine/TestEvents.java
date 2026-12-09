/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine;

import com.micropay.fraud.engine.event.AccountType;
import com.micropay.fraud.engine.event.TransactionEvent;
import com.micropay.fraud.engine.event.TransactionKind;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class TestEvents {

    public static final String TENANT = "default";

    private TestEvents() {}

    public static TransactionEvent savings(TransactionKind kind, long accountId, Long clientId, long amount, Instant at) {
        return new TransactionEvent(TENANT, UUID.randomUUID().toString(),
                kind == TransactionKind.DEPOSIT ? "SavingsDepositBusinessEvent" : "SavingsWithdrawalBusinessEvent", kind,
                AccountType.SAVINGS, accountId, clientId, null, BigDecimal.valueOf(amount), "UGX", at, null, "Mobile Money", false);
    }
}
