/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.data;

/**
 * One line of a report's history: created, changed, sent for approval, approved, rejected, submitted or exported.
 */
public record FiaEventData(Long id, String event, String fromStatus, String toStatus, String comment, Long userId, String username,
        String createdOn) {
}
