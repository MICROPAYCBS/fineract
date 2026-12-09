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

/**
 * One reason a transaction looks suspicious.
 *
 * @param score
 *            how strongly this reason alone points to fraud, 0 to 100
 */
public record RuleHit(String code, int score, String detail) {
}
