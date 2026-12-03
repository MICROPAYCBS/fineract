/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
