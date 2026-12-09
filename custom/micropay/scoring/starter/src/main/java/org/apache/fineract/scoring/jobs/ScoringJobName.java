/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.jobs;

/**
 * Job names contributed by the scoring module, registered through {@link ScoringJobConfig} instead of extending
 * Fineract's {@code JobName} enum.
 */
public enum ScoringJobName {

    BEHAVIOURAL_SCORING("Credit Scoring Behavioural Run"); //

    private final String name;

    ScoringJobName(final String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return this.name;
    }
}
