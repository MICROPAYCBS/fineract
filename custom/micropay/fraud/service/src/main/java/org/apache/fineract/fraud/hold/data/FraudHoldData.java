/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.hold.data;

import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class FraudHoldData {

    private final Long id;
    private final FraudHoldEntityType entityType;
    private final Long entityId;
    private final FraudHoldStatus status;
    private final FraudHoldSource source;
    private final String reason;
    private final String externalReference;
    private final Long createdBy;
    private final LocalDateTime createdOnUtc;
    private final Long releasedBy;
    private final LocalDateTime releasedOnUtc;
    private final String releaseNote;
    private final List<FraudHoldEffectData> effects;

    public boolean isActive() {
        return status == FraudHoldStatus.ACTIVE;
    }

    public FraudHoldData withEffects(List<FraudHoldEffectData> newEffects) {
        return new FraudHoldData(id, entityType, entityId, status, source, reason, externalReference, createdBy, createdOnUtc, releasedBy,
                releasedOnUtc, releaseNote, newEffects);
    }
}
