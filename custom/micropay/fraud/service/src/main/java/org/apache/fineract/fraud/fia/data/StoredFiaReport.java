/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.data;

import java.time.LocalDate;

/**
 * A report row as stored, for the write side.
 */
public record StoredFiaReport(Long id, FiaReportType reportType, String reference, FiaReportStatus status, Long clientId,
        LocalDate suspicionFormedOn, LocalDate dueOn, String grounds, String actionTaken, Long createdBy, Long lastModifiedBy,
        Long sentForApprovalBy, LocalDate approvedOn, int version, LocalDate periodFrom, LocalDate periodTo) {

    /** A suspicious transaction report, which has no period. */
    public StoredFiaReport(Long id, FiaReportType reportType, String reference, FiaReportStatus status, Long clientId,
            LocalDate suspicionFormedOn, LocalDate dueOn, String grounds, String actionTaken, Long createdBy, Long lastModifiedBy,
            Long sentForApprovalBy, LocalDate approvedOn, int version) {
        this(id, reportType, reference, status, clientId, suspicionFormedOn, dueOn, grounds, actionTaken, createdBy, lastModifiedBy,
                sentForApprovalBy, approvedOn, version, null, null);
    }

    /** Users who prepared the report: its creator, its last editor and whoever sent it for approval. */
    public boolean preparedBy(Long userId) {
        return userId != null && (userId.equals(createdBy) || userId.equals(lastModifiedBy) || userId.equals(sentForApprovalBy));
    }
}
