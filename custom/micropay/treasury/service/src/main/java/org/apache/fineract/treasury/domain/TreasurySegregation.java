/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.domain;

import java.util.Objects;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;

/**
 * Separation of duties: the user who performed a step may not perform the next one on the same transfer or float
 * request, whatever permissions they hold.
 */
public final class TreasurySegregation {

    private TreasurySegregation() {}

    /**
     * @param previousStep
     *            the step already taken, for example {@code requested}
     * @param previousUserId
     *            who took it
     * @param step
     *            the step being attempted, for example {@code approve}
     * @param userId
     *            who attempts it
     */
    public static void requireDifferentUser(final String entity, final Long entityId, final String previousStep, final Long previousUserId,
            final String step, final Long userId) {
        if (previousUserId != null && Objects.equals(previousUserId, userId)) {
            throw new TreasuryWorkflowException(entity, "same.user",
                    "The user who " + previousStep + " " + entity + " " + entityId + " cannot also " + step + " it", entityId, previousStep,
                    step);
        }
    }
}
