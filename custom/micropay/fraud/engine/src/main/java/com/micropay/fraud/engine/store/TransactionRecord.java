/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.store;

import com.micropay.fraud.engine.event.TransactionEvent;

/**
 * A scored transaction as stored, with the feature vector the anomaly model learns from.
 */
public record TransactionRecord(TransactionEvent event, int riskScore, Double anomalyScore, String features, Integer ruleSetVersion) {
}
