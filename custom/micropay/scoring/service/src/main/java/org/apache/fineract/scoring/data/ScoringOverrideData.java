/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.data;

import java.time.OffsetDateTime;

/**
 * An override of a scoring decision. {@code effective} is true for the override that currently applies to the loan.
 */
public record ScoringOverrideData(Long id, Long decisionId, Long loanId, String fromOutcome, String toOutcome, Long reasonId, String reason,
        String comment, boolean effective, Long createdBy, OffsetDateTime createdOn) {
}
