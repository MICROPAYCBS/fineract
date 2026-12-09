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

/**
 * A report in the list. Dates are ISO strings; user fields are usernames.
 *
 * @param overdue
 *            not yet submitted and the due date has passed
 */
public record FiaReportListItem(Long id, String reportType, String reference, String status, Long clientId, String clientName,
        String clientAccountNo, String periodFrom, String periodTo, String suspicionFormedOn, String dueOn, boolean overdue,
        String fiaReference, String submittedOn, String createdBy, String createdOn, String lastModifiedOn, int alertCount,
        int transactionCount) {
}
