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
 * What the fraud engine last reported about a customer's alerts.
 */
public record RiskSignals(int openAlerts, int confirmedAlerts, int openWatchlistMatches) {

    public static final RiskSignals NONE = new RiskSignals(0, 0, 0);
}
