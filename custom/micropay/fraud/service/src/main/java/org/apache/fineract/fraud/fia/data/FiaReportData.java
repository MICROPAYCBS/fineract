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

import java.util.List;

/**
 * One report with its alerts, transactions, history and the customer as the XML will describe them. Dates are ISO
 * strings; user fields are usernames.
 *
 * @param workingDaysLeft
 *            working days from today to the due date (negative when overdue); null once submitted
 * @param preparedByYou
 *            the signed-in user created, last changed or sent the report, so cannot approve or reject it
 * @param xmlAvailable
 *            the approved goAML XML is stored and can be downloaded
 * @param party
 *            the customer's current details; the stored XML keeps the details as they were at approval
 */
public record FiaReportData(Long id, String reportType, String reference, String status, Long clientId, String clientName,
        String clientAccountNo, String officeName, String periodFrom, String periodTo, String suspicionFormedOn, String dueOn,
        boolean overdue, Integer workingDaysLeft, String grounds, String actionTaken, String fiaReference, String submittedOn,
        String submittedBy, String createdBy, String createdOn, String lastModifiedBy, String lastModifiedOn, String sentForApprovalBy,
        String sentForApprovalOn, String approvedBy, String approvedOn, String rejectedBy, String rejectedReason, String payloadSha256,
        boolean xmlAvailable, boolean preparedByYou, List<FiaAlertData> alerts, List<FiaTransactionData> transactions,
        List<FiaEventData> events, FiaPartyData party) {
}
