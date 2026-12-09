/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.rule;

import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.event.TransactionEvent;
import com.micropay.fraud.engine.feature.BehaviourFeatures;
import java.util.Optional;

/**
 * A fraud pattern. Every Spring bean implementing this runs on every scored transaction.
 */
public interface FraudRule {

    Optional<RuleHit> evaluate(TransactionEvent event, BehaviourFeatures features, FraudEngineProperties.Rules config);
}
