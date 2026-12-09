/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ruleset.data;

/**
 * What the fraud engine needs: the version in force now and the next scheduled one (so it switches on time), with the
 * server's clock. Either version may be null.
 */
public record EffectiveFraudRuleSets(FraudRuleSetData current, FraudRuleSetData next, String serverTime) {
}
