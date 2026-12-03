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
package org.apache.fineract.fraud.fia.service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.fia.data.FiaPartyData;
import org.apache.fineract.fraud.fia.data.FiaReportData;
import org.apache.fineract.fraud.fia.data.FiaReportStatus;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.apache.fineract.fraud.fia.exception.FiaReportNotFoundException;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The FIA reports list, one report in full, the transactions a report can include, and the exports (each export is
 * written to the report's history).
 */
@Service
@RequiredArgsConstructor
public class FiaReportReadService {

    private final FiaReportRepository repository;
    private final FiaPartyReader partyReader;
    private final FiaTransactionReader transactionReader;

    public static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    public record Export(String fileName, String contentType, byte[] body) {
    }

    public FiaReportRepository.Page list(FiaReportRepository.ListFilter filter) {
        return repository.list(filter);
    }

    public FiaReportData retrieve(Long id, Long currentUserId) {
        final FiaReportRepository.DetailRow row = repository.detail(id).orElseThrow(() -> new FiaReportNotFoundException(id));
        final String status = row.string("status");
        final LocalDate today = DateUtils.getLocalDateOfTenant();
        final LocalDate due = row.string("due_on") == null ? null : LocalDate.parse(row.string("due_on"));
        final Long clientId = (Long) row.values().get("client_id");
        Integer workingDaysLeft = null;
        if (due != null && !FiaReportStatus.SUBMITTED.name().equals(status)) {
            final Long office = clientId == null ? null : repository.clientOffice(clientId).orElse(null);
            final LocalDate from = today.isBefore(due) ? today : due;
            final LocalDate to = today.isBefore(due) ? due : today;
            workingDaysLeft = new FiaWorkingDays(office == null ? java.util.Set.of() : repository.holidays(office, from, to))
                    .workingDaysBetween(today, due);
        }
        final boolean preparedByYou = currentUserId != null && (Objects.equals(currentUserId, row.values().get("created_by"))
                || Objects.equals(currentUserId, row.values().get("last_modified_by"))
                || Objects.equals(currentUserId, row.values().get("sent_for_approval_by")));
        final FiaPartyData party = clientId == null ? null : partyReader.read(clientId).orElse(null);
        return new FiaReportData((Long) row.values().get("id"), row.string("report_type"), row.string("reference"), status, clientId,
                row.string("client_name"), row.string("client_account_no"), row.string("office_name"), row.string("period_from"),
                row.string("period_to"), row.string("suspicion_formed_on"), row.string("due_on"),
                FiaReportRepository.isOverdue(status, due, today), workingDaysLeft, row.string("grounds"), row.string("action_taken"),
                row.string("fia_reference"), row.string("submitted_on"), row.string("submitted_by_name"), row.string("created_by_name"),
                row.string("created_on_utc"), row.string("modified_by_name"), row.string("last_modified_on_utc"),
                row.string("sent_by_name"), row.string("sent_for_approval_on_utc"), row.string("approved_by_name"),
                row.string("approved_on_utc"), row.string("rejected_by_name"), row.string("rejected_reason"), row.string("payload_sha256"),
                row.string("payload_sha256") != null, preparedByYou, repository.alerts(id), repository.transactions(id),
                repository.events(id), party);
    }

    public List<FiaTransactionData> candidates(Long clientId, LocalDate from, LocalDate to) {
        if (!repository.clientExists(clientId)) {
            throw new ClientNotFoundException(clientId);
        }
        final LocalDate end = to != null ? to : DateUtils.getLocalDateOfTenant();
        final LocalDate start = from != null ? from : end.minusDays(90);
        return transactionReader.candidates(clientId, start, end);
    }

    /** The customer's details as a report would give them, for the preview while a report is prepared. */
    public FiaPartyData party(Long clientId) {
        return partyReader.read(clientId).orElseThrow(() -> new ClientNotFoundException(clientId));
    }

    public List<Map<String, Object>> reportsForAlert(Long alertId) {
        return repository.reportsForAlert(alertId);
    }

    /**
     * The approved goAML XML (only once approved), or a CSV or Excel workbook of the report (any time). Records the
     * export in the report's history.
     */
    @Transactional
    public Export export(Long id, String format, Long userId) {
        final FiaReportData report = retrieve(id, userId);
        final Export export;
        if ("xml".equalsIgnoreCase(format)) {
            final String xml = repository.payload(id)
                    .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.fia.report.xml.not.ready",
                            "The goAML XML of report " + report.reference() + " is written when the report is approved", id));
            export = new Export(report.reference() + ".xml", "application/xml; charset=UTF-8", xml.getBytes(StandardCharsets.UTF_8));
        } else if ("xlsx".equalsIgnoreCase(format)) {
            export = new Export(report.reference() + ".xlsx", XLSX, FiaExcelWriter.write(report));
        } else {
            export = new Export(report.reference() + ".csv", "text/csv; charset=UTF-8",
                    FiaCsvWriter.write(report).getBytes(StandardCharsets.UTF_8));
        }
        final FiaReportStatus status = FiaReportStatus.valueOf(report.status());
        repository.insertEvent(id, FiaConstants.EVENT_EXPORTED, status, status, export.fileName(), userId,
                DateUtils.getAuditLocalDateTime());
        return export;
    }
}
