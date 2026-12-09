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

/**
 * A tier set by hand. Dates are ISO strings; user fields are usernames.
 */
public record RiskOverrideData(Long id, Long clientId, String tier, String reason, String expiryDate, String status, String requestedBy,
        Long requestedById, String requestedOn, String decidedBy, String decidedOn, String decisionNote, String endedBy, String endedOn) {
}
