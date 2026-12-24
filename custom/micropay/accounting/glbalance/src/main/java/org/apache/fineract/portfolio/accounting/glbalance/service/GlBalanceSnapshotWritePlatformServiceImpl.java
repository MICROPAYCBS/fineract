/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glbalance.service;

import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.accounting.glbalance.GlBalanceSnapshotConstants;
import org.apache.fineract.portfolio.accounting.glbalance.domain.GlBalanceSnapshotRepository;
import org.apache.fineract.portfolio.accounting.glbalance.domain.GlBalanceSnapshotTracking;
import org.apache.fineract.portfolio.accounting.glbalance.domain.GlBalanceSnapshotTrackingRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class GlBalanceSnapshotWritePlatformServiceImpl implements GlBalanceSnapshotWritePlatformService {

    private static final LocalDate FALLBACK_START_DATE = LocalDate.of(2010, 1, 1);

    /** Covers entries that were being saved while the last run read the journal, and so were not in its snapshots. */
    private static final Duration LAST_RUN_OVERLAP = Duration.ofHours(1);

    /**
     * The shared bean, which joins the transaction of the repositories. A template on the tenant's own data source
     * would insert on a second connection and wait for ever on the rows this transaction has just deleted.
     */
    private final JdbcTemplate jdbcTemplate;
    private final GlBalanceSnapshotRepository glBalanceSnapshotRepository;
    private final GlBalanceSnapshotTrackingRepository glBalanceSnapshotTrackingRepository;
    private final MicropayConfigurationService micropayConfigurationService;

    @Override
    @Transactional
    public int backfillSnapshots(final Long jobExecutionId) {
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        final LocalDate targetDate = businessDate.minusDays(1);
        if (targetDate.isBefore(FALLBACK_START_DATE)) {
            return 0;
        }
        final LocalDate dailyWindowStart = businessDate.minusDays(resolveDailyRetentionDays());
        final LocalDate earliestEntryDate = findEarliestEntryDate().orElse(dailyWindowStart);

        purgeDailySnapshotsBefore(dailyWindowStart);
        final LocalDate dailyFrom = dailyWindowStart.isBefore(earliestEntryDate) ? earliestEntryDate : dailyWindowStart;
        final int rowsAffected = sealMonths(YearMonth.from(earliestEntryDate), dailyWindowStart, jobExecutionId)
                + buildDailySnapshots(dailyFrom, targetDate, jobExecutionId);
        log.info("GL balance snapshot backfill completed through {} ({} sparse rows written/updated)", targetDate, rowsAffected);
        return rowsAffected;
    }

    @Override
    @Transactional
    public int updateSnapshotsIncrementally(final Long jobExecutionId) {
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        final LocalDate targetDate = businessDate.minusDays(1);
        if (targetDate.isBefore(FALLBACK_START_DATE)) {
            return 0;
        }
        final LocalDate dailyWindowStart = businessDate.minusDays(resolveDailyRetentionDays());

        purgeDailySnapshotsBefore(dailyWindowStart);
        final Optional<LocalDate> earliestLateEntry = findEarliestEntryDateSinceLastRun(targetDate);

        final LocalDate nextDaily = glBalanceSnapshotTrackingRepository
                .findMaxSnapshotDateToByGranularity(GlBalanceSnapshotConstants.GRANULARITY_DAILY).map(last -> last.plusDays(1))
                .orElse(dailyWindowStart);
        final LocalDate firstStaleDay = earliestLateEntry.filter(date -> date.isBefore(nextDaily)).orElse(nextDaily);
        final LocalDate dailyFrom = firstStaleDay.isBefore(dailyWindowStart) ? dailyWindowStart : firstStaleDay;

        // The months already sealed are read from the snapshots: older tracking rows also cover months that were still
        // inside the daily window and so were never sealed.
        final YearMonth firstOpenMonth = glBalanceSnapshotRepository
                .findMaxSnapshotDateByGranularity(GlBalanceSnapshotConstants.GRANULARITY_MONTHLY)
                .map(last -> YearMonth.from(last).plusMonths(1))
                .orElseGet(() -> YearMonth.from(findEarliestEntryDate().orElse(dailyWindowStart)));
        final YearMonth firstStaleMonth = earliestLateEntry.map(YearMonth::from).filter(month -> month.isBefore(firstOpenMonth))
                .orElse(firstOpenMonth);

        final int rowsAffected = sealMonths(firstStaleMonth, dailyWindowStart, jobExecutionId)
                + buildDailySnapshots(dailyFrom, targetDate, jobExecutionId);
        log.info("GL balance snapshot incremental update through {} ({} sparse rows written/updated)", targetDate, rowsAffected);
        return rowsAffected;
    }

    /** Seals every month end, from the given month on, that has left the daily window. */
    private int sealMonths(final YearMonth from, final LocalDate dailyWindowStart, final Long jobExecutionId) {
        int rowsAffected = 0;
        YearMonth month = from;
        while (month.atEndOfMonth().isBefore(dailyWindowStart)) {
            rowsAffected += buildSnapshotForDate(month.atEndOfMonth(), GlBalanceSnapshotConstants.GRANULARITY_MONTHLY, true);
            month = month.plusMonths(1);
        }
        recordTracking(GlBalanceSnapshotConstants.GRANULARITY_MONTHLY, from.atDay(1), month.minusMonths(1).atEndOfMonth(), jobExecutionId);
        return rowsAffected;
    }

    private int buildDailySnapshots(final LocalDate from, final LocalDate to, final Long jobExecutionId) {
        int rowsAffected = 0;
        LocalDate date = from;
        while (!date.isAfter(to)) {
            rowsAffected += buildSnapshotForDate(date, GlBalanceSnapshotConstants.GRANULARITY_DAILY, false);
            date = date.plusDays(1);
        }
        recordTracking(GlBalanceSnapshotConstants.GRANULARITY_DAILY, from, to, jobExecutionId);
        return rowsAffected;
    }

    private int buildSnapshotForDate(final LocalDate snapshotDate, final String granularity, final boolean seal) {
        glBalanceSnapshotRepository.deleteBySnapshotDateAndGranularity(snapshotDate, granularity);

        final String insertSql = """
                INSERT INTO m_gl_balance_snapshot (
                    snapshot_date, snapshot_granularity, office_id, department_id, gl_account_id, currency_code,
                    closing_balance_base, closing_balance_foreign, is_sealed, created_on_utc
                )
                SELECT
                    ?,
                    ?,
                    je.office_id,
                    COALESCE(je.department_id, 0),
                    je.account_id,
                    je.currency_code,
                    SUM(CASE WHEN je.type_enum = 2 THEN je.amount ELSE -je.amount END),
                    SUM(CASE WHEN je.type_enum = 2 THEN je.amount ELSE -je.amount END),
                    ?,
                    ?
                FROM acc_gl_journal_entry je
                WHERE je.entry_date <= ?
                GROUP BY je.office_id, COALESCE(je.department_id, 0), je.account_id, je.currency_code
                HAVING SUM(CASE WHEN je.type_enum = 2 THEN je.amount ELSE -je.amount END) <> 0
                """;

        final OffsetDateTime now = DateUtils.getAuditOffsetDateTime();
        return jdbcTemplate.update(insertSql, snapshotDate, granularity, seal, now, snapshotDate);
    }

    private void purgeDailySnapshotsBefore(final LocalDate dailyWindowStart) {
        jdbcTemplate.update("DELETE FROM m_gl_balance_snapshot WHERE snapshot_granularity = ? AND snapshot_date < ?",
                GlBalanceSnapshotConstants.GRANULARITY_DAILY, dailyWindowStart);
    }

    private Optional<LocalDate> findEarliestEntryDate() {
        final List<LocalDate> results = jdbcTemplate.query("SELECT MIN(entry_date) FROM acc_gl_journal_entry",
                (rs, rowNum) -> rs.getObject(1, LocalDate.class));
        if (results.isEmpty() || results.getFirst() == null) {
            return Optional.empty();
        }
        return Optional.of(results.getFirst());
    }

    /**
     * The earliest date of the entries saved since the last run. Snapshots from that date on may lack them. The
     * creation time is enough: an entry's amount, date, account and office never change, and a correction is a new
     * entry.
     */
    private Optional<LocalDate> findEarliestEntryDateSinceLastRun(final LocalDate targetDate) {
        return glBalanceSnapshotTrackingRepository.findLastRunTime()
                .map(lastRun -> jdbcTemplate.queryForObject(
                        "SELECT MIN(entry_date) FROM acc_gl_journal_entry WHERE created_on_utc >= ? AND entry_date <= ?", LocalDate.class,
                        lastRun.minus(LAST_RUN_OVERLAP), targetDate));
    }

    private void recordTracking(final String granularity, final LocalDate from, final LocalDate to, final Long jobExecutionId) {
        if (to.isBefore(from)) {
            return;
        }
        final GlBalanceSnapshotTracking tracking = new GlBalanceSnapshotTracking();
        tracking.setSnapshotGranularity(granularity);
        tracking.setSnapshotDateFrom(from);
        tracking.setSnapshotDateTo(to);
        tracking.setJobExecutionId(jobExecutionId);
        tracking.setCreatedOnUtc(DateUtils.getAuditOffsetDateTime());
        glBalanceSnapshotTrackingRepository.save(tracking);
    }

    private int resolveDailyRetentionDays() {
        final Integer configured = micropayConfigurationService.getGlBalanceSnapshotDailyRetentionDays();
        if (configured == null || configured < 1) {
            return GlBalanceSnapshotConstants.DAILY_RETENTION_DAYS;
        }
        return configured;
    }
}
