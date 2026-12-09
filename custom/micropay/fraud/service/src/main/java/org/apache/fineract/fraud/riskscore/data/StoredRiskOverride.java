/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.data;

import java.time.LocalDate;

/**
 * The fields of an override the services work with.
 */
public record StoredRiskOverride(Long id, Long clientId, RiskTier tier, String reason, LocalDate expiryDate, RiskOverrideStatus status,
        Long requestedBy) {

    public boolean inForce(LocalDate today) {
        return status == RiskOverrideStatus.ACTIVE && (expiryDate == null || !expiryDate.isBefore(today));
    }
}
