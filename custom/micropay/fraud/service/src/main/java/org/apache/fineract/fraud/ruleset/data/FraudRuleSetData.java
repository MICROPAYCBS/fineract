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

import java.util.Map;

/**
 * One version of the fraud rules. status is DRAFT, PENDING (sent for approval), SCHEDULED (approved, effective later),
 * ACTIVE (in force), RETIRED (replaced by a later version) or CANCELLED (a scheduled version called off). Times are ISO
 * instants (UTC).
 */
public record FraudRuleSetData(Long id, int versionNo, String status, String description, Map<String, Object> settings,
        String effectiveFrom, String createdBy, Long createdById, String createdOn, String lastModifiedBy, Long lastModifiedById,
        String lastModifiedOn, String submittedBy, Long submittedById, String submittedOn, String approvedBy, Long approvedById,
        String approvedOn, String rejectedBy, String rejectedOn, String rejectReason, String cancelledBy, String cancelledOn) {

    public FraudRuleSetData withStatus(String newStatus) {
        return new FraudRuleSetData(id, versionNo, newStatus, description, settings, effectiveFrom, createdBy, createdById, createdOn,
                lastModifiedBy, lastModifiedById, lastModifiedOn, submittedBy, submittedById, submittedOn, approvedBy, approvedById,
                approvedOn, rejectedBy, rejectedOn, rejectReason, cancelledBy, cancelledOn);
    }
}
