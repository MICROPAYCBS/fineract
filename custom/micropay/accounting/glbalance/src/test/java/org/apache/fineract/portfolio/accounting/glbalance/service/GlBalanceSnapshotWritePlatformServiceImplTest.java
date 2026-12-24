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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.accounting.glbalance.domain.GlBalanceSnapshotRepository;
import org.apache.fineract.portfolio.accounting.glbalance.domain.GlBalanceSnapshotTracking;
import org.apache.fineract.portfolio.accounting.glbalance.domain.GlBalanceSnapshotTrackingRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class GlBalanceSnapshotWritePlatformServiceImplTest {

    private static final long JOB = 77L;
    private static final String DAILY = "DAILY";
    private static final String MONTHLY = "MONTHLY";
    /** With ten days of daily snapshots the daily window opens on 5 June. */
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 6, 15);
    private static final LocalDate WINDOW_START = LocalDate.of(2026, 6, 5);
    private static final LocalDate YESTERDAY = LocalDate.of(2026, 6, 14);
    private static final LocalDate APRIL_END = LocalDate.of(2026, 4, 30);
    private static final LocalDate MAY_END = LocalDate.of(2026, 5, 31);

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private GlBalanceSnapshotRepository glBalanceSnapshotRepository;
    @Mock
    private GlBalanceSnapshotTrackingRepository glBalanceSnapshotTrackingRepository;
    @Mock
    private MicropayConfigurationService micropayConfigurationService;

    @InjectMocks
    private GlBalanceSnapshotWritePlatformServiceImpl underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default Tenant", "UTC", null));
        businessDate(BUSINESS_DATE);
        lenient().when(micropayConfigurationService.getGlBalanceSnapshotDailyRetentionDays()).thenReturn(10);
        lenient().when(jdbcTemplate.update(startsWith("INSERT"), any(), any(), any(), any(), any())).thenReturn(2);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void nothingIsBuiltBeforeTheFirstSupportedDate() {
        businessDate(LocalDate.of(2010, 1, 1));

        assertThat(underTest.updateSnapshotsIncrementally(JOB)).isZero();
        assertThat(underTest.backfillSnapshots(JOB)).isZero();
        verifyNoInteractions(jdbcTemplate, glBalanceSnapshotRepository, glBalanceSnapshotTrackingRepository);
    }

    @Nested
    class Backfill {

        @Test
        void sealsTheMonthsBeforeTheDailyWindowAndBuildsEveryDayInsideIt() {
            earliestEntry(LocalDate.of(2026, 4, 20));

            final int rows = underTest.backfillSnapshots(JOB);

            assertThat(built()).containsExactly("MONTHLY 2026-04-30 sealed", "MONTHLY 2026-05-31 sealed", "DAILY 2026-06-05",
                    "DAILY 2026-06-06", "DAILY 2026-06-07", "DAILY 2026-06-08", "DAILY 2026-06-09", "DAILY 2026-06-10", "DAILY 2026-06-11",
                    "DAILY 2026-06-12", "DAILY 2026-06-13", "DAILY 2026-06-14");
            assertThat(rows).isEqualTo(24);
            assertThat(tracked()).containsExactly("MONTHLY 2026-04-01 2026-05-31", "DAILY 2026-06-05 2026-06-14");
        }

        @Test
        void replacesWhatWasBuiltBefore() {
            earliestEntry(YESTERDAY);

            underTest.backfillSnapshots(JOB);

            final InOrder order = inOrder(glBalanceSnapshotRepository, jdbcTemplate);
            order.verify(jdbcTemplate).update(startsWith("DELETE"), eq(DAILY), eq(WINDOW_START));
            order.verify(glBalanceSnapshotRepository).deleteBySnapshotDateAndGranularity(YESTERDAY, DAILY);
            order.verify(jdbcTemplate).update(startsWith("INSERT"), eq(YESTERDAY), eq(DAILY), eq(false), any(), eq(YESTERDAY));
        }

        @Test
        void startsAtTheFirstEntryWhenItIsInsideTheDailyWindow() {
            earliestEntry(LocalDate.of(2026, 6, 13));

            underTest.backfillSnapshots(JOB);

            assertThat(built()).containsExactly("DAILY 2026-06-13", "DAILY 2026-06-14");
            assertThat(tracked()).containsExactly("DAILY 2026-06-13 2026-06-14");
        }

        @Test
        void sealsNoMonthWhenThereAreNoEntries() {
            earliestEntry(null);

            underTest.backfillSnapshots(JOB);

            assertThat(built()).hasSize(10).allMatch(snapshot -> snapshot.startsWith(DAILY));
        }

        @Test
        void buildsNothingWhenTheOnlyEntriesAreOfToday() {
            earliestEntry(BUSINESS_DATE);

            assertThat(underTest.backfillSnapshots(JOB)).isZero();

            assertThat(tracked()).isEmpty();
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(ints = { 0, -1 })
        void keepsNinetyDaysWhenTheSettingHasNoUsableValue(final Integer configured) {
            when(micropayConfigurationService.getGlBalanceSnapshotDailyRetentionDays()).thenReturn(configured);
            earliestEntry(YESTERDAY);

            underTest.backfillSnapshots(JOB);

            verify(jdbcTemplate).update(startsWith("DELETE"), eq(DAILY), eq(BUSINESS_DATE.minusDays(90)));
        }
    }

    @Nested
    class NightlyUpdate {

        @Test
        void addsTheDaysSinceTheLastRun() {
            lastDaily(LocalDate.of(2026, 6, 12));
            lastSealed(MAY_END);

            assertThat(underTest.updateSnapshotsIncrementally(JOB)).isEqualTo(4);

            assertThat(built()).containsExactly("DAILY 2026-06-13", "DAILY 2026-06-14");
            assertThat(tracked()).containsExactly("DAILY 2026-06-13 2026-06-14");
        }

        @Test
        void sealsAMonthOnceItLeavesTheDailyWindow() {
            lastDaily(YESTERDAY);
            lastSealed(APRIL_END);

            underTest.updateSnapshotsIncrementally(JOB);

            assertThat(built()).containsExactly("MONTHLY 2026-05-31 sealed");
            assertThat(tracked()).containsExactly("MONTHLY 2026-05-01 2026-05-31");
        }

        @Test
        void leavesAMonthOpenWhileItsLastDayIsInsideTheDailyWindow() {
            businessDate(LocalDate.of(2026, 6, 10));
            lastDaily(LocalDate.of(2026, 6, 9));
            lastSealed(APRIL_END);

            assertThat(underTest.updateSnapshotsIncrementally(JOB)).isZero();

            assertThat(tracked()).isEmpty();
        }

        @Test
        void sealsFromTheFirstEntryWhenNoMonthWasEverSealed() {
            lastDaily(YESTERDAY);
            lastSealed(null);
            earliestEntry(LocalDate.of(2026, 4, 20));

            underTest.updateSnapshotsIncrementally(JOB);

            assertThat(built()).containsExactly("MONTHLY 2026-04-30 sealed", "MONTHLY 2026-05-31 sealed");
        }

        @Test
        void fillsTheWholeWindowOnTheFirstRunAndAfterALongBreak() {
            lastSealed(MAY_END);
            lastDaily(null);
            underTest.updateSnapshotsIncrementally(JOB);
            lastDaily(LocalDate.of(2026, 1, 1));
            underTest.updateSnapshotsIncrementally(JOB);

            assertThat(tracked()).containsExactly("DAILY 2026-06-05 2026-06-14", "DAILY 2026-06-05 2026-06-14");
        }

        @Test
        void rebuildsTheDaysFromAnEntryPostedLateWithAnEarlierDate() {
            lastDaily(YESTERDAY);
            lastSealed(MAY_END);
            lateEntry(LocalDate.of(2026, 6, 12));

            underTest.updateSnapshotsIncrementally(JOB);

            assertThat(built()).containsExactly("DAILY 2026-06-12", "DAILY 2026-06-13", "DAILY 2026-06-14");
        }

        @Test
        void rebuildsSealedMonthsAndTheWholeWindowForAMuchOlderDate() {
            lastDaily(YESTERDAY);
            lastSealed(MAY_END);
            lateEntry(LocalDate.of(2026, 4, 20));

            underTest.updateSnapshotsIncrementally(JOB);

            assertThat(tracked()).containsExactly("MONTHLY 2026-04-01 2026-05-31", "DAILY 2026-06-05 2026-06-14");
        }

        @Test
        void rebuildsNothingWhenNoEntryWasAddedSinceTheLastRun() {
            lastDaily(YESTERDAY);
            lastSealed(MAY_END);
            lateEntry(null);

            assertThat(underTest.updateSnapshotsIncrementally(JOB)).isZero();
        }

        @Test
        void stillAddsTheNewDaysWhenTheEntriesSinceTheLastRunAreNotLate() {
            lastDaily(LocalDate.of(2026, 6, 13));
            lastSealed(MAY_END);
            lateEntry(YESTERDAY);

            underTest.updateSnapshotsIncrementally(JOB);

            assertThat(built()).containsExactly("DAILY 2026-06-14");
        }

        @Test
        void removesDailySnapshotsThatHaveLeftTheWindowOnEveryRun() {
            lastDaily(YESTERDAY);
            lastSealed(MAY_END);

            underTest.updateSnapshotsIncrementally(JOB);

            verify(jdbcTemplate).update(contains("snapshot_date < ?"), eq(DAILY), eq(WINDOW_START));
        }
    }

    private void lateEntry(final LocalDate date) {
        final OffsetDateTime lastRun = OffsetDateTime.of(2026, 6, 14, 2, 30, 0, 0, ZoneOffset.UTC);
        when(glBalanceSnapshotTrackingRepository.findLastRunTime()).thenReturn(Optional.of(lastRun));
        when(jdbcTemplate.queryForObject(contains("created_on_utc >= ?"), eq(LocalDate.class), eq(lastRun.minusHours(1)), eq(YESTERDAY)))
                .thenReturn(date);
    }

    private void businessDate(final LocalDate date) {
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.COB_DATE, date.minusDays(1), BusinessDateType.BUSINESS_DATE, date)));
    }

    private void earliestEntry(final LocalDate date) {
        when(jdbcTemplate.query(anyString(), ArgumentMatchers.<RowMapper<LocalDate>>any()))
                .thenReturn(Collections.singletonList(date));
    }

    private void lastDaily(final LocalDate date) {
        when(glBalanceSnapshotTrackingRepository.findMaxSnapshotDateToByGranularity(DAILY)).thenReturn(Optional.ofNullable(date));
    }

    private void lastSealed(final LocalDate date) {
        when(glBalanceSnapshotRepository.findMaxSnapshotDateByGranularity(MONTHLY)).thenReturn(Optional.ofNullable(date));
    }

    /** The snapshots inserted, in order, each checked to hold the entries up to its own date. */
    private List<String> built() {
        final ArgumentCaptor<Object> values = ArgumentCaptor.forClass(Object.class);
        verify(jdbcTemplate, atLeast(1)).update(startsWith("INSERT"), values.capture(), values.capture(), values.capture(),
                values.capture(), values.capture());
        final Object[] all = values.getAllValues().toArray();
        return IntStream.range(0, all.length / 5).mapToObj(i -> Arrays.copyOfRange(all, i * 5, i * 5 + 5)).map(row -> {
            assertThat(row[4]).isEqualTo(row[0]);
            return row[1] + " " + row[0] + (Boolean.TRUE.equals(row[2]) ? " sealed" : "");
        }).toList();
    }

    private List<String> tracked() {
        final ArgumentCaptor<GlBalanceSnapshotTracking> saved = ArgumentCaptor.forClass(GlBalanceSnapshotTracking.class);
        verify(glBalanceSnapshotTrackingRepository, atLeast(0)).save(saved.capture());
        assertThat(saved.getAllValues()).allSatisfy(row -> {
            assertThat(row.getJobExecutionId()).isEqualTo(JOB);
            assertThat(row.getCreatedOnUtc()).isNotNull();
        });
        return saved.getAllValues().stream()
                .map(row -> row.getSnapshotGranularity() + " " + row.getSnapshotDateFrom() + " " + row.getSnapshotDateTo()).toList();
    }
}
