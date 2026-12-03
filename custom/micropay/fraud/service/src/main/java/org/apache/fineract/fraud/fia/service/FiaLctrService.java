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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.fraud.fia.data.FiaReportStatus;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.apache.fineract.fraud.fia.data.StoredFiaReport;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings;
import org.apache.fineract.fraud.ruleset.service.FraudRuleSetReadService;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the large cash transaction report (LCTR) of a period from the customers' cash transactions: every cash savings
 * deposit or withdrawal and loan disbursement or repayment, not reversed, whose local amount reaches the threshold, or
 * (when aggregation is on) whose customer's cash in the same direction that day reaches it together. Foreign currency
 * is converted with Treasury's rate for the day; a line with no rate is included for review. There is one report per
 * period: a run builds it, a later run of the same period builds it again while it is a draft or rejected (keeping the
 * lines someone excluded), and leaves it alone once it is waiting for approval, approved or submitted.
 */
@Slf4j
@Service
public class FiaLctrService {

    /** How long one large cash report covers. */
    public enum Period {

        DAILY, WEEKLY, MONTHLY;

        public LocalDate start(LocalDate day) {
            return switch (this) {
                case DAILY -> day;
                case WEEKLY -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                case MONTHLY -> day.withDayOfMonth(1);
            };
        }

        public LocalDate end(LocalDate day) {
            return switch (this) {
                case DAILY -> day;
                case WEEKLY -> day.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
                case MONTHLY -> day.with(TemporalAdjusters.lastDayOfMonth());
            };
        }

        static Period parse(String value) {
            try {
                return value == null || value.isBlank() ? DAILY : valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException("The large cash period must be DAILY, WEEKLY or MONTHLY, not " + value, e);
            }
        }
    }

    /** What a run did: CREATED, REBUILT, UNCHANGED (the period's report is past review) or NONE (nothing to report). */
    public record RunResult(String outcome, LocalDate day, Long reportId, String reference, String status, int lines, int needsReview,
            String message) {
    }

    private final PlatformSecurityContext context;
    private final FiaReportRepository repository;
    private final FiaTransactionReader transactionReader;
    private final FraudRuleSetReadService ruleSets;

    /**
     * The large cash settings of the fraud rules in force: the threshold (the local currency's reporting threshold),
     * daily aggregation, the period and the working days to file.
     */
    public record Settings(BigDecimal threshold, boolean aggregateDaily, Period period, int dueWorkingDays) {
    }

    public FiaLctrService(PlatformSecurityContext context, FiaReportRepository repository, FiaTransactionReader transactionReader,
            FraudRuleSetReadService ruleSets) {
        this.context = context;
        this.repository = repository;
        this.transactionReader = transactionReader;
        this.ruleSets = ruleSets;
    }

    /** Read at each run, so a newly approved version of the fraud rules applies from the next run. */
    public Settings settings() {
        final FraudRuleSettings rules = ruleSets.inForce();
        return new Settings(rules.largeCashThreshold(transactionReader.localCurrency()), rules.largeCashAggregateDaily(),
                Period.parse(rules.largeCashPeriod()), rules.largeCashDueWorkingDays());
    }

    /** The nightly run: the previous business day. */
    @Transactional
    public RunResult runForPreviousBusinessDay() {
        return run(DateUtils.getBusinessLocalDate().minusDays(1));
    }

    /** Builds (or builds again) the report of the period that holds the day, covering the period up to that day. */
    @Transactional
    public RunResult run(LocalDate day) {
        final Long userId = context.authenticatedUser().getId();
        final Settings settings = settings();
        final Period period = settings.period();
        final LocalDate from = period.start(day);
        final StoredFiaReport existing = repository.findLctr(from).orElse(null);
        if (existing != null && !existing.status().editable()) {
            return new RunResult("UNCHANGED", day, existing.id(), existing.reference(), existing.status().name(),
                    repository.transactions(existing.id()).size(), 0, "Report " + existing.reference() + " is "
                            + existing.status().name().toLowerCase(Locale.ROOT).replace('_', ' ') + " and was left as it is");
        }
        final LocalDate to = existing != null && existing.periodTo() != null && existing.periodTo().isAfter(day) ? existing.periodTo()
                : day;
        final List<FiaTransactionData> lines = select(transactionReader.cashBetween(from, to), settings.threshold(),
                settings.aggregateDaily());
        final LocalDateTime now = DateUtils.getAuditLocalDateTime();
        final LocalDate due = dueDate(period.end(day), settings.dueWorkingDays());
        final int review = (int) lines.stream().filter(t -> t.amountLocal() == null).count();
        if (existing == null) {
            if (lines.isEmpty()) {
                return new RunResult("NONE", day, null, null, null, 0, 0,
                        "No cash transaction from " + from + " to " + to + " reaches the threshold; no report was made");
            }
            final String reference = repository.nextReference(FiaReportType.LCTR, from.getYear());
            final Long id = repository.insertLctr(reference, from, to, due, userId, now);
            repository.replaceTransactions(id, lines);
            repository.insertEvent(id, FiaConstants.EVENT_BUILT, null, FiaReportStatus.DRAFT, summary(from, to, lines.size(), review),
                    userId, now);
            log.info("FIA large cash report {} made for {} to {} with {} lines", reference, from, to, lines.size());
            return new RunResult("CREATED", day, id, reference, FiaReportStatus.DRAFT.name(), lines.size(), review, null);
        }
        final Map<String, FiaTransactionData> before = new HashMap<>();
        repository.transactions(existing.id()).forEach(t -> before.put(t.key(), t));
        final List<FiaTransactionData> kept = new ArrayList<>(lines.size());
        for (FiaTransactionData line : lines) {
            final FiaTransactionData old = before.get(line.key());
            kept.add(old != null && old.excluded() ? line.withExclusion(true, old.excludeReason()) : line);
        }
        repository.replaceTransactions(existing.id(), kept);
        repository.updateLctrPeriod(existing.id(), to, due, userId, now);
        repository.insertEvent(existing.id(), FiaConstants.EVENT_BUILT, existing.status(), existing.status(),
                summary(from, to, kept.size(), review) + " (built again)", userId, now);
        log.info("FIA large cash report {} built again for {} to {} with {} lines", existing.reference(), from, to, kept.size());
        return new RunResult("REBUILT", day, existing.id(), existing.reference(), existing.status().name(), kept.size(), review, null);
    }

    /**
     * The lines a large cash report holds: each transaction whose local amount reaches the threshold (SINGLE); with
     * aggregation, each transaction of a customer whose cash in the same direction on the same day reaches it together
     * (AGGREGATE); and each foreign currency transaction with no exchange rate (NO_RATE), for review.
     */
    static List<FiaTransactionData> select(List<FiaTransactionData> cash, BigDecimal threshold, boolean aggregate) {
        final Map<String, BigDecimal> totals = new LinkedHashMap<>();
        if (aggregate) {
            for (FiaTransactionData t : cash) {
                if (t.amountLocal() != null) {
                    totals.merge(dayKey(t), t.amountLocal(), BigDecimal::add);
                }
            }
        }
        final List<FiaTransactionData> lines = new ArrayList<>();
        for (FiaTransactionData t : cash) {
            if (t.amountLocal() == null) {
                lines.add(t.withBasis(FiaTransactionData.BASIS_NO_RATE));
            } else if (t.amountLocal().compareTo(threshold) >= 0) {
                lines.add(t.withBasis(FiaTransactionData.BASIS_SINGLE));
            } else if (aggregate && totals.get(dayKey(t)).compareTo(threshold) >= 0) {
                lines.add(t.withBasis(FiaTransactionData.BASIS_AGGREGATE));
            }
        }
        lines.sort(Comparator.comparing(FiaTransactionData::transactionDate).thenComparing(FiaTransactionData::clientId)
                .thenComparing(FiaTransactionData::direction).thenComparing(FiaTransactionData::transactionId));
        return lines;
    }

    private static String dayKey(FiaTransactionData t) {
        return t.clientId() + "|" + t.transactionDate() + "|" + t.direction();
    }

    private static String summary(LocalDate from, LocalDate to, int lines, int review) {
        return lines + " cash transaction" + (lines == 1 ? "" : "s") + " at or above the threshold from " + from + " to " + to
                + (review > 0 ? "; " + review + " without an exchange rate to review" : "");
    }

    /** Working days after the period ends, skipping weekends and the head office's holidays. */
    LocalDate dueDate(LocalDate periodEnd, int dueWorkingDays) {
        final Long office = repository.headOffice().orElse(null);
        final Set<LocalDate> holidays = office == null ? Set.of()
                : repository.holidays(office, periodEnd, periodEnd.plusDays(dueWorkingDays * 7L + 31));
        return new FiaWorkingDays(holidays).plusWorkingDays(periodEnd, dueWorkingDays);
    }
}
