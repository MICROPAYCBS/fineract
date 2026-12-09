/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.fineract;

import com.micropay.fraud.engine.event.TransactionEvent;
import com.micropay.fraud.engine.store.AccountOwnerRepository;
import java.time.Clock;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Fills in the client behind a transaction: from the event itself (transfers), from what the engine has learnt before,
 * or from Fineract. Without any of these the transaction is judged against its account's history alone.
 */
@Component
@RequiredArgsConstructor
public class AccountOwnerResolver {

    private final AccountOwnerRepository owners;
    private final FineractClient fineract;
    private final Clock clock;

    public TransactionEvent resolve(TransactionEvent event) {
        if (event.clientId() != null) {
            owners.save(event.tenantId(), event.accountType(), event.accountId(), event.clientId(), clock.instant());
            return event;
        }
        final Optional<Long> known = owners.findClientId(event.tenantId(), event.accountType(), event.accountId());
        if (known.isPresent()) {
            return event.withClientId(known.get());
        }
        final Optional<Long> looked = fineract.findClientId(event.tenantId(), event.accountType(), event.accountId());
        looked.ifPresent(clientId -> owners.save(event.tenantId(), event.accountType(), event.accountId(), clientId, clock.instant()));
        return looked.map(event::withClientId).orElse(event);
    }
}
