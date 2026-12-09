/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.alert;

import java.time.Instant;

/**
 * One analyst change to an alert, with the alert's state after it.
 *
 * @param actor
 *            who made the change, as the calling application reports it (the dashboard sends the signed-in user)
 */
public record AlertHistoryEntry(Instant changedAt, String actor, AlertStatus status, AlertVerdict verdict, String assignedTo, String note) {
}
