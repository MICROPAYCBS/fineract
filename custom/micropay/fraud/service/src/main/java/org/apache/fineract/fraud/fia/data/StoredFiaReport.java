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
