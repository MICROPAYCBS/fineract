/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.store;

import com.micropay.fraud.engine.event.AccountType;
import com.micropay.fraud.engine.event.TransactionEvent;
import java.util.List;

/**
 * Whose behaviour a transaction is compared with: the client when known, so activity across all of a client's accounts
 * counts together, otherwise the account itself.
 */
public record Subject(String tenantId, Long clientId, AccountType accountType, Long accountId) {

    public static Subject of(TransactionEvent event) {
        return new Subject(event.tenantId(), event.clientId(), event.accountType(), event.accountId());
    }

    public boolean isClient() {
        return clientId != null;
    }

    String whereClause() {
        return isClient() ? "tenant_id = ? AND client_id = ?" : "tenant_id = ? AND account_type = ? AND account_id = ?";
    }

    List<Object> whereParams() {
        return isClient() ? List.of(tenantId, clientId) : List.of(tenantId, accountType.name(), accountId);
    }
}
