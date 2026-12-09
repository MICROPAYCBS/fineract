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

import java.util.Map;

/**
 * A fraud engine alert attached to a report.
 *
 * @param snapshot
 *            the alert as the staff app read it from the fraud engine when it was attached (amount, score, reasons)
 */
public record FiaAlertData(Long alertId, Map<String, Object> snapshot) {
}
