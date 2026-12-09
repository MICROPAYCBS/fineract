/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.treasury.domain.TreasuryDealEvent;
import org.apache.fineract.treasury.domain.TreasuryDealEventRepository;
import org.apache.fineract.treasury.domain.TreasuryDealEventType;

/** Writes a deal's history line, dated the business date. */
final class DealEvents {

    private DealEvents() {}

    static void record(final TreasuryDealEventRepository repository, final Long dealId, final TreasuryDealEventType type, final Long userId,
            final String note, final String transactionId) {
        final TreasuryDealEvent event = new TreasuryDealEvent();
        event.setDealId(dealId);
        event.setEventType(type);
        event.setBusinessDate(DateUtils.getBusinessLocalDate());
        event.setUserId(userId);
        event.setNote(note == null ? null : note.length() > 1000 ? note.substring(0, 1000) : note);
        event.setTransactionId(transactionId);
        event.setCreatedOnUtc(DateUtils.getAuditOffsetDateTime());
        repository.save(event);
    }
}
