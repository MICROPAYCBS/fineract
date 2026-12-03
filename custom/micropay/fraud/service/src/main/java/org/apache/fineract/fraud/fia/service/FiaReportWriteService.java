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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.fraud.fia.data.FiaAlertData;
import org.apache.fineract.fraud.fia.data.FiaPartyData;
import org.apache.fineract.fraud.fia.data.FiaReportStatus;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.apache.fineract.fraud.fia.data.StoredFiaReport;
import org.apache.fineract.fraud.fia.exception.FiaReportNotFoundException;
import org.apache.fineract.fraud.fia.goaml.FiaGoAmlSettings;
import org.apache.fineract.fraud.fia.goaml.FiaGoAmlWriter;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The life of a suspicious transaction report: prepared as a DRAFT, sent for approval, approved or rejected by a user
 * who did not prepare it, then marked submitted with FIA's reference. Approval writes the goAML XML once and keeps it
 * with its SHA-256; from then on the report cannot change. Every step is kept in the report's history.
 */
@Service
public class FiaReportWriteService {

    private final PlatformSecurityContext context;
    private final FiaReportRepository repository;
    private final FiaReportDataValidator validator;
    private final FiaTransactionReader transactionReader;
    private final FiaPartyReader partyReader;
    private final FiaGoAmlSettings goAmlSettings;
    private final int strDueWorkingDays;

    public FiaReportWriteService(PlatformSecurityContext context, FiaReportRepository repository, FiaReportDataValidator validator,
            FiaTransactionReader transactionReader, FiaPartyReader partyReader, FiaGoAmlSettings goAmlSettings,
            @Value("${" + FiaConstants.STR_DUE_WORKING_DAYS_PROPERTY + ":2}") int strDueWorkingDays) {
        this.context = context;
        this.repository = repository;
        this.validator = validator;
        this.transactionReader = transactionReader;
        this.partyReader = partyReader;
        this.goAmlSettings = goAmlSettings;
        this.strDueWorkingDays = strDueWorkingDays;
    }

    @Transactional
    public CommandProcessingResult create(JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final LocalDate today = today();
        final FiaReportDataValidator.ContentValues values = validator.validateCreate(command.json(), today);
        requireClient(values.clientId());
        final LocalDate suspicion = values.suspicionFormedOn() != null ? values.suspicionFormedOn() : today;
        final LocalDate due = dueDate(values.clientId(), suspicion);
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final String reference = repository.nextReference(values.type(), today.getYear());
        final Long id = repository.insert(values.type(), reference, values.clientId(), suspicion, due, values.grounds(),
                values.actionTaken(), userId, now);
        if (values.alerts() != null) {
            repository.replaceAlerts(id, values.alerts());
        }
        if (values.transactions() != null) {
            repository.replaceTransactions(id, loadTransactions(values.clientId(), values.transactions()));
        }
        repository.insertEvent(id, FiaConstants.EVENT_CREATED, null, FiaReportStatus.DRAFT, null, userId, now);
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("reference", reference);
        changes.put("dueOn", due.toString());
        return result(command, id, values.clientId(), changes);
    }

    @Transactional
    public CommandProcessingResult update(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredFiaReport report = load(id);
        if (report.reportType() == FiaReportType.LCTR) {
            throw new GeneralPlatformDomainRuleException("error.msg.fia.report.lctr.not.editable", "Large cash report " + report.reference()
                    + " changes only by excluding or including its lines, or by running the period again", id);
        }
        if (!report.status().editable()) {
            throw notInStatus(report, "changed", "it is " + label(report.status()));
        }
        final FiaReportDataValidator.ContentValues values = validator.validateUpdate(command.json(), today());
        final Long clientId = values.clientSent() ? values.clientId() : report.clientId();
        if (values.clientSent()) {
            requireClient(clientId);
        }
        final LocalDate suspicion = values.suspicionFormedOnSent() && values.suspicionFormedOn() != null ? values.suspicionFormedOn()
                : report.suspicionFormedOn();
        final LocalDate due = suspicion == null ? report.dueOn() : dueDate(clientId, suspicion);
        final String grounds = values.groundsSent() ? values.grounds() : report.grounds();
        final String action = values.actionTakenSent() ? values.actionTaken() : report.actionTaken();
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        repository.updateContent(id, clientId, suspicion, due, grounds, action, userId, now);
        if (values.alerts() != null) {
            repository.replaceAlerts(id, values.alerts());
        }
        if (values.transactions() != null) {
            repository.replaceTransactions(id, loadTransactions(clientId, values.transactions()));
        } else if (values.clientSent() && !java.util.Objects.equals(clientId, report.clientId())) {
            repository.replaceTransactions(id, List.of());
        }
        repository.insertEvent(id, FiaConstants.EVENT_UPDATED, report.status(), FiaReportStatus.DRAFT,
                report.status() == FiaReportStatus.REJECTED ? "Changed after rejection" : null, userId, now);
        return result(command, id, clientId, Map.of("dueOn", due == null ? "" : due.toString()));
    }

    @Transactional
    public CommandProcessingResult submit(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredFiaReport report = load(id);
        if (!report.status().editable()) {
            throw notInStatus(report, "sent for approval", "it is " + label(report.status()));
        }
        final String note = validator.validateNote(command.json());
        final List<String> missing = new ArrayList<>();
        // a large cash report is complete as built; lines without an exchange rate are checked on approval
        if (report.reportType() == FiaReportType.STR && report.clientId() == null) {
            missing.add("the customer");
        }
        if (report.reportType() == FiaReportType.STR) {
            if (report.suspicionFormedOn() == null) {
                missing.add("the date suspicion was formed");
            }
            if (report.grounds() == null || report.grounds().trim().length() < FiaConstants.GROUNDS_MIN_LENGTH_TO_SUBMIT) {
                missing.add("the grounds for suspicion (at least " + FiaConstants.GROUNDS_MIN_LENGTH_TO_SUBMIT + " characters)");
            }
        }
        if (!missing.isEmpty()) {
            throw new GeneralPlatformDomainRuleException("error.msg.fia.report.incomplete",
                    "Report " + report.reference() + " cannot be sent for approval without " + String.join(", ", missing), id);
        }
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        repository.markSentForApproval(id, userId, now);
        repository.insertEvent(id, FiaConstants.EVENT_SENT_FOR_APPROVAL, report.status(), FiaReportStatus.PENDING_APPROVAL, note, userId,
                now);
        return result(command, id, report.clientId(), Map.of("status", FiaReportStatus.PENDING_APPROVAL.name()));
    }

    @Transactional
    public CommandProcessingResult approve(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredFiaReport report = load(id);
        requirePendingAndNotPreparer(report, userId, "approved");
        final String note = validator.validateNote(command.json());
        final boolean lctr = report.reportType() == FiaReportType.LCTR;
        final FiaPartyData party = lctr ? null
                : partyReader.read(report.clientId()).orElseThrow(() -> new ClientNotFoundException(report.clientId()));
        final List<FiaTransactionData> transactions = withLocalAmounts(id, repository.transactions(id));
        final Map<Long, FiaPartyData> parties = new LinkedHashMap<>();
        if (lctr) {
            for (FiaTransactionData t : transactions) {
                if (!t.excluded() && !parties.containsKey(t.clientId())) {
                    parties.put(t.clientId(), partyReader.read(t.clientId()).orElseThrow(() -> new ClientNotFoundException(t.clientId())));
                }
            }
        }
        final List<FiaAlertData> alerts = repository.alerts(id);
        final String[] names = repository.userNames(userId).orElse(new String[] { null, null, null });
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final FiaGoAmlWriter writer = new FiaGoAmlWriter(goAmlSettings);
        final FiaGoAmlWriter.Report content = new FiaGoAmlWriter.Report(
                lctr ? goAmlSettings.lctrReportCode() : goAmlSettings.strReportCode(), report.reference(), now,
                party == null ? null : party.officeName(), new FiaGoAmlWriter.Person(names[0], names[1], names[2]), report.grounds(),
                report.actionTaken(), party, transactions, reasonCodes(alerts), lctr ? parties : null);
        final List<String> problems = writer.problems(content);
        if (!problems.isEmpty()) {
            throw new GeneralPlatformDomainRuleException("error.msg.fia.report.not.ready",
                    "Report " + report.reference() + " cannot be approved: " + String.join("; ", problems), id);
        }
        final String xml = writer.write(content);
        final String invalid = writer.validate(xml);
        if (invalid != null) {
            throw new GeneralPlatformDomainRuleException("error.msg.fia.report.schema.invalid",
                    "The goAML XML of report " + report.reference() + " does not match FIA's schema: " + invalid, id);
        }
        final String sha256 = sha256(xml);
        repository.markApproved(id, userId, now, xml, sha256);
        repository.insertEvent(id, FiaConstants.EVENT_APPROVED, FiaReportStatus.PENDING_APPROVAL, FiaReportStatus.APPROVED, note, userId,
                now);
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", FiaReportStatus.APPROVED.name());
        changes.put("payloadSha256", sha256);
        return result(command, id, report.clientId(), changes);
    }

    /**
     * Fills in the local amount of foreign currency transactions that had no exchange rate when they were added, so a
     * rate recorded in Treasury afterwards counts without sending the report back. Saved with the approval (rolled back
     * if it fails).
     */
    private List<FiaTransactionData> withLocalAmounts(Long reportId, List<FiaTransactionData> transactions) {
        final List<FiaTransactionData> filled = new ArrayList<>(transactions.size());
        for (FiaTransactionData t : transactions) {
            if (t.amountLocal() != null || t.excluded()) {
                filled.add(t);
                continue;
            }
            final BigDecimal local = transactionReader.toLocal(t.amount(), t.currency(), LocalDate.parse(t.transactionDate()));
            if (local == null) {
                filled.add(t);
                continue;
            }
            repository.updateAmountLocal(reportId, t.accountType(), t.transactionId(), local);
            filled.add(t.withAmountLocal(local));
        }
        return filled;
    }

    @Transactional
    public CommandProcessingResult reject(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredFiaReport report = load(id);
        requirePendingAndNotPreparer(report, userId, "rejected");
        final String reason = validator.validateReject(command.json());
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        repository.markRejected(id, userId, reason);
        repository.insertEvent(id, FiaConstants.EVENT_REJECTED, FiaReportStatus.PENDING_APPROVAL, FiaReportStatus.REJECTED, reason, userId,
                now);
        return result(command, id, report.clientId(), Map.of("status", FiaReportStatus.REJECTED.name()));
    }

    @Transactional
    public CommandProcessingResult markSubmitted(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredFiaReport report = load(id);
        if (report.status() != FiaReportStatus.APPROVED) {
            throw notInStatus(report, "marked submitted", "only an approved report can be, and it is " + label(report.status()));
        }
        final FiaReportDataValidator.SubmittedValues values = validator.validateSubmitted(command.json(), today(), report.approvedOn());
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        repository.markSubmitted(id, values.fiaReference(), values.submittedOn(), userId);
        final String comment = "FIA reference " + values.fiaReference() + ", submitted on " + values.submittedOn()
                + (values.note() == null ? "" : ". " + values.note());
        repository.insertEvent(id, FiaConstants.EVENT_SUBMITTED, FiaReportStatus.APPROVED, FiaReportStatus.SUBMITTED, comment, userId, now);
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", FiaReportStatus.SUBMITTED.name());
        changes.put("fiaReference", values.fiaReference());
        changes.put("reference", report.reference());
        return result(command, id, report.clientId(), changes);
    }

    @Transactional
    public CommandProcessingResult delete(Long id, JsonCommand command) {
        context.authenticatedUser();
        final StoredFiaReport report = load(id);
        if (report.reportType() == FiaReportType.LCTR) {
            throw new GeneralPlatformDomainRuleException("error.msg.fia.report.lctr.not.deletable",
                    "Large cash report " + report.reference() + " cannot be deleted; exclude the lines that should not be reported", id);
        }
        if (!report.status().editable()) {
            throw notInStatus(report, "deleted", "it is " + label(report.status()) + "; only drafts and rejected reports can be deleted");
        }
        repository.delete(id);
        return result(command, id, report.clientId(), Map.of("reference", report.reference()));
    }

    /**
     * Excludes a line of a draft or rejected report, with the reason, or includes it again. The user counts as a
     * preparer of the report afterwards; a rejected report goes back to draft.
     */
    @Transactional
    public CommandProcessingResult exclude(Long id, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final StoredFiaReport report = load(id);
        if (!report.status().editable()) {
            throw notInStatus(report, "changed", "it is " + label(report.status()));
        }
        final FiaReportDataValidator.ExclusionValues values = validator.validateExclusion(command.json());
        if (!repository.setExclusion(id, values.accountType(), values.transactionId(), values.excluded(), values.reason())) {
            throw new GeneralPlatformDomainRuleException(
                    "error.msg.fia.report.transaction.not.in.report", "Report " + report.reference() + " has no "
                            + values.accountType().toLowerCase(java.util.Locale.ROOT) + " transaction " + values.transactionId(),
                    values.transactionId());
        }
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        repository.markChanged(id, userId, now);
        final String line = values.accountType().toLowerCase(java.util.Locale.ROOT) + " transaction " + values.transactionId();
        repository.insertEvent(id, FiaConstants.EVENT_UPDATED, report.status(), FiaReportStatus.DRAFT,
                values.excluded() ? "Excluded " + line + ": " + values.reason() : "Included " + line + " again", userId, now);
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("accountType", values.accountType());
        changes.put("transactionId", values.transactionId());
        changes.put("excluded", values.excluded());
        return result(command, id, report.clientId(), changes);
    }

    /**
     * The due date: the configured number of working days after suspicion was formed, skipping the office's holidays.
     */
    LocalDate dueDate(Long clientId, LocalDate suspicion) {
        final Long office = clientId == null ? null : repository.clientOffice(clientId).orElse(null);
        final Set<java.time.LocalDate> holidays = office == null ? Set.of()
                : repository.holidays(office, suspicion, suspicion.plusDays(strDueWorkingDays * 7L + 31));
        return new FiaWorkingDays(holidays).plusWorkingDays(suspicion, strDueWorkingDays);
    }

    private List<FiaTransactionData> loadTransactions(Long clientId, List<FiaReportDataValidator.TransactionRef> refs) {
        final List<FiaTransactionData> rows = new ArrayList<>();
        for (FiaReportDataValidator.TransactionRef ref : refs) {
            final FiaTransactionData row = transactionReader.find(ref.accountType(), ref.transactionId())
                    .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.fia.report.transaction.invalid",
                            ref.accountType().toLowerCase(java.util.Locale.ROOT) + " transaction " + ref.transactionId()
                                    + " does not exist, is reversed, or is not a deposit, withdrawal, disbursement or repayment",
                            ref.transactionId()));
            if (!row.clientId().equals(clientId)) {
                throw new GeneralPlatformDomainRuleException("error.msg.fia.report.transaction.other.client",
                        "Transaction " + ref.transactionId() + " is not on an account of the report's customer", ref.transactionId());
            }
            rows.add(row);
        }
        return rows;
    }

    static Set<String> reasonCodes(List<FiaAlertData> alerts) {
        final Set<String> codes = new LinkedHashSet<>();
        for (FiaAlertData alert : alerts) {
            if (alert.snapshot() != null && alert.snapshot().get("reasons") instanceof List<?> reasons) {
                for (Object reason : reasons) {
                    if (reason instanceof Map<?, ?> map && map.get("code") != null) {
                        codes.add(map.get("code").toString());
                    }
                }
            }
        }
        return codes;
    }

    static String sha256(String xml) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void requireClient(Long clientId) {
        if (clientId == null || !repository.clientExists(clientId)) {
            throw new ClientNotFoundException(clientId);
        }
    }

    private void requirePendingAndNotPreparer(StoredFiaReport report, Long userId, String what) {
        if (report.status() != FiaReportStatus.PENDING_APPROVAL) {
            throw notInStatus(report, what, "it is " + label(report.status()) + ", not waiting for approval");
        }
        if (report.preparedBy(userId)) {
            throw new GeneralPlatformDomainRuleException("error.msg.fia.report.same.user",
                    "Report " + report.reference() + " must be " + what + " by a user other than the one who prepared it", report.id());
        }
    }

    private StoredFiaReport load(Long id) {
        return repository.find(id).orElseThrow(() -> new FiaReportNotFoundException(id));
    }

    private static GeneralPlatformDomainRuleException notInStatus(StoredFiaReport report, String what, String why) {
        return new GeneralPlatformDomainRuleException("error.msg.fia.report.status",
                "Report " + report.reference() + " cannot be " + what + ": " + why, report.id());
    }

    private static String label(FiaReportStatus status) {
        return status.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
    }

    private static CommandProcessingResult result(JsonCommand command, Long id, Long clientId, Map<String, Object> changes) {
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(id).withClientId(clientId).with(changes)
                .build();
    }

    private static LocalDate today() {
        return DateUtils.getLocalDateOfTenant();
    }
}
