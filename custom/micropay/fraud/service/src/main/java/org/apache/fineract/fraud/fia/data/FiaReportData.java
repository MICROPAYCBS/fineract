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
