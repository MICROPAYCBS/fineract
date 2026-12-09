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

import java.time.LocalDateTime;

/** A rule set version as stored, for the write side. effectiveFrom is UTC. */
public record StoredFraudRuleSet(Long id, int versionNo, String status, String description, FraudRuleSettings settings,
        LocalDateTime effectiveFrom, Long createdBy, Long lastModifiedBy, Long submittedBy) {
}
