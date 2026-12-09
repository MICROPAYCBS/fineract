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
 * Decision outcome, ordered from least to most severe so that the worst of several outcomes can be taken with
 * {@link #worst(ScoringOutcome, ScoringOutcome)}.
 */
public enum ScoringOutcome {

    APPROVE, REFER, DECLINE;

    public static ScoringOutcome worst(final ScoringOutcome first, final ScoringOutcome second) {
        if (first == null) {
            return second;
        }
        if (second == null) {
            return first;
        }
        return first.ordinal() >= second.ordinal() ? first : second;
    }
}
