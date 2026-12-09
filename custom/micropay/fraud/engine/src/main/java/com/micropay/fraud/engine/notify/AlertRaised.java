/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.notify;

import com.micropay.fraud.engine.alert.AlertType;
import com.micropay.fraud.engine.scoring.Severity;

/**
 * Published when an alert is stored. Listeners act on it only after the transaction commits, so a rolled-back alert is
 * never announced.
 *
 * @param summary
 *            the strongest reason, in words, for the message body
 */
public record AlertRaised(Long alertId, String tenantId, AlertType type, Severity severity, int score, Long clientId, String summary) {
}
