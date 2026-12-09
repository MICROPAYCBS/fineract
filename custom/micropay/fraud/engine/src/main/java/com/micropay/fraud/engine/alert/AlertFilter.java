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

import com.micropay.fraud.engine.scoring.Severity;
import java.time.Instant;

/**
 * Optional filters for the alert queue; null means "any".
 */
public record AlertFilter(String tenantId, AlertType type, AlertStatus status, Severity severity, Long clientId, Instant from, Instant to,
        String assignedTo) {

    public AlertFilter(String tenantId, AlertType type, AlertStatus status, Severity severity, Long clientId, Instant from, Instant to) {
        this(tenantId, type, status, severity, clientId, from, to, null);
    }
}
