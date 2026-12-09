/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.hold.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.hold.data.FraudHoldData;
import org.apache.fineract.fraud.hold.data.FraudHoldEntityType;
import org.apache.fineract.fraud.hold.data.FraudHoldStatus;
import org.apache.fineract.fraud.hold.exception.FraudHoldNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FraudHoldReadService {

    private static final int DEFAULT_LIMIT = 200;
    private static final int MAX_LIMIT = 1000;

    private final FraudHoldRepository holdRepository;

    public FraudHoldData retrieveHold(Long holdId) {
        final FraudHoldData hold = holdRepository.findById(holdId).orElseThrow(() -> new FraudHoldNotFoundException(holdId));
        return hold.withEffects(holdRepository.findEffects(holdId));
    }

    public List<FraudHoldData> retrieveHolds(FraudHoldEntityType entityType, Long entityId, FraudHoldStatus status, Integer limit) {
        final int effectiveLimit = limit == null || limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        return holdRepository.find(entityType, entityId, status, effectiveLimit);
    }
}
