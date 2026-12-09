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

import jakarta.validation.constraints.Size;

/**
 * An analyst's change to an alert. Fields left null keep their current value.
 *
 * @param actor
 *            who is making the change, recorded in the alert's history
 */
public record AlertUpdate(AlertStatus status, AlertVerdict verdict, @Size(max = 100) String assignedTo, @Size(max = 1000) String note,
        @Size(max = 100) String actor) {
}
