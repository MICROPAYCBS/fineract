/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.domain;

/**
 * Why a scoring decision was made: a loan event (SUBMIT, APPROVE, DISBURSE), a request (MANUAL) or the nightly
 * behavioural run (NIGHTLY, with no loan).
 */
public enum ScoringTrigger {
    SUBMIT, APPROVE, DISBURSE, MANUAL, NIGHTLY
}
