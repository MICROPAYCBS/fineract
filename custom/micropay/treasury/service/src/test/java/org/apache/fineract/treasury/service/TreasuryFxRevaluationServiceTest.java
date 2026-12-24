/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryEventType;
import org.apache.fineract.treasury.domain.TreasuryFxRate;
import org.apache.fineract.treasury.domain.TreasuryFxRateRepository;
import org.apache.fineract.treasury.domain.TreasuryFxRevalConfig;
import org.apache.fineract.treasury.domain.TreasuryFxRevalConfigRepository;
import org.apache.fineract.treasury.domain.TreasuryFxRevaluation;
import org.apache.fineract.treasury.domain.TreasuryFxRevaluationRepository;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.fx.FxRateSource;
import org.apache.fineract.treasury.fx.FxRateStatus;
import org.apache.fineract.treasury.fx.FxRateType;
import org.apache.fineract.treasury.fx.FxRevaluationStatus;
import org.apache.fineract.treasury.serialization.TreasuryFxDataValidator;
import org.apache.fineract.treasury.service.TreasuryPostingPlanner.Leg;
import org.apache.fineract.treasury.service.TreasuryReferenceDataLookup.GlAccountInfo;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepositoryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

class TreasuryFxRevaluationServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 16);
    private static final long GL = 10L;
    private static final long ADJUSTMENT = 11L;
    private static final long GAIN = 12L;
    private static final long LOSS = 13L;
    private static final long OFFICE = 2L;

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryFxRevalConfigRepository configs = mock(TreasuryFxRevalConfigRepository.class);
    private final TreasuryFxRevaluationRepository revaluations = mock(TreasuryFxRevaluationRepository.class);
    private final TreasuryFxRateRepository rates = mock(TreasuryFxRateRepository.class);
    private final TreasuryJournalPoster poster = mock(TreasuryJournalPoster.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasuryAccountRepository accounts = mock(TreasuryAccountRepository.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final JdbcOperations jdbcOperations = mock(JdbcOperations.class);
    private final AppUserRepositoryWrapper users = mock(AppUserRepositoryWrapper.class);
    private final TreasuryLimitEngine limits = mock(TreasuryLimitEngine.class);
    private final TreasuryFxDataValidator validator = new TreasuryFxDataValidator(new FromJsonHelper());
    private final TreasuryFxConfig fxConfig = new TreasuryFxConfig("UGX", 3);
    private final TreasuryFxRevaluationService service = new TreasuryFxRevaluationService(this.validator, this.actor, this.configs,
            this.revaluations, new TreasuryFxRateService(this.validator, this.actor, this.rates, this.fxConfig, this.lookup), this.fxConfig,
            this.poster, this.lookup, this.accounts, this.jdbc, mock(PlatformTransactionManager.class), this.users, this.limits);

    private final List<TreasuryFxRevaluation> stored = new ArrayList<>();
    private final List<TreasuryFxRate> usdRates = new ArrayList<>();
    private final Map<LocalDate, BigDecimal> movements = new HashMap<>();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        when(this.jdbc.getJdbcOperations()).thenReturn(this.jdbcOperations);
        doAnswer(call -> {
            final RowCallbackHandler handler = call.getArgument(1);
            for (final LocalDate date : this.movements.keySet().stream().sorted().toList()) {
                final ResultSet row = mock(ResultSet.class);
                when(row.getLong("office_id")).thenReturn(OFFICE);
                when(row.getDate("entry_date")).thenReturn(Date.valueOf(date));
                when(row.getBigDecimal("net")).thenReturn(this.movements.get(date));
                handler.processRow(row);
            }
            return null;
        }).when(this.jdbcOperations).query(any(PreparedStatementCreator.class), any(RowCallbackHandler.class));
        when(this.configs.findByActiveTrueOrderByCurrencyCodeAscGlAccountIdAsc()).thenReturn(List.of(config()));
        when(this.revaluations.saveAndFlush(any())).thenAnswer(call -> {
            final TreasuryFxRevaluation row = call.getArgument(0);
            if (row.getId() == null) {
                row.setId(100L + this.stored.size());
                this.stored.add(row);
            }
            return row;
        });
        when(this.revaluations.findByGlAccountIdAndOfficeIdAndCurrencyCodeAndStatusOrderByRevaluationDateAscIdAsc(GL, OFFICE, "USD",
                FxRevaluationStatus.POSTED))
                .thenAnswer(call -> this.stored.stream().filter(r -> r.getStatus() == FxRevaluationStatus.POSTED).toList());
        when(this.revaluations.findById(anyLong()))
                .thenAnswer(call -> this.stored.stream().filter(r -> r.getId().equals(call.getArgument(0))).findFirst());
        when(this.revaluations.findAll()).thenAnswer(call -> List.copyOf(this.stored));
        when(this.rates.findByBaseCurrencyAndQuoteCurrencyAndStatusOrderByRateDateAscIdAsc("UGX", "USD", FxRateStatus.ACTIVE))
                .thenReturn(this.usdRates);
        when(this.poster.post(any(), anyLong(), anyString(), any(), anyString(), any(), any()))
                .thenAnswer(call -> "TR-FXR-" + call.getArgument(1));
        when(this.poster.reverse(any(), anyLong(), anyString(), any(), anyString())).thenAnswer(call -> "TR-FXRX-" + call.getArgument(1));
        when(this.lookup.decimalPlaces("UGX")).thenReturn(0);
        when(this.lookup.isOrganisationCurrency("USD")).thenReturn(true);
        when(this.lookup.organisationCurrencies()).thenReturn(List.of("EUR", "UGX", "USD"));
        when(this.actor.userId(any())).thenReturn(5L);
        rate(TODAY.minusDays(10), "3700");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aHigherRateIsAGainOnTheAdjustmentAccount() {
        this.movements.put(TODAY.minusDays(10), new BigDecimal("100"));
        rate(TODAY, "3750");

        run("{}");

        final TreasuryFxRevaluation row = this.stored.getFirst();
        assertThat(row.getFcBalance()).isEqualByComparingTo("100");
        assertThat(row.getBaseEquivalent()).isEqualByComparingTo("375000");
        assertThat(row.getCarriedBase()).isEqualByComparingTo("370000");
        assertThat(row.getAdjustment()).isEqualByComparingTo("5000");
        assertThat(row.getTransactionId()).isEqualTo("TR-FXR-100");
        assertThat(postedLegs()).usingRecursiveFieldByFieldElementComparator().containsExactly(
                new Leg(OFFICE, ADJUSTMENT, JournalEntryType.DEBIT, new BigDecimal("5000")),
                new Leg(OFFICE, GAIN, JournalEntryType.CREDIT, new BigDecimal("5000")));
    }

    @Test
    void aLowerRateIsALossOnTheAdjustmentAccount() {
        this.movements.put(TODAY.minusDays(10), new BigDecimal("100"));
        rate(TODAY, "3680");

        run("{}");

        assertThat(postedLegs()).usingRecursiveFieldByFieldElementComparator().containsExactly(
                new Leg(OFFICE, LOSS, JournalEntryType.DEBIT, new BigDecimal("2000")),
                new Leg(OFFICE, ADJUSTMENT, JournalEntryType.CREDIT, new BigDecimal("2000")));
    }

    @Test
    void aCreditBalanceLosesWhenTheRateRises() {
        this.movements.put(TODAY.minusDays(10), new BigDecimal("-100"));
        rate(TODAY, "3750");

        run("{}");

        assertThat(this.stored.getFirst().getAdjustment()).isEqualByComparingTo("-5000");
        assertThat(postedLegs().getFirst().glAccountId()).isEqualTo(LOSS);
    }

    @Test
    void aRerunPostsNothingAndALaterRatePostsOnlyTheDifference() {
        this.movements.put(TODAY.minusDays(10), new BigDecimal("100"));
        rate(TODAY.minusDays(1), "3750");
        run("{\"asOfDate\": \"2026-10-15\"}");
        run("{\"asOfDate\": \"2026-10-15\"}");
        rate(TODAY, "3760");
        run("{}");

        assertThat(this.stored).extracting(TreasuryFxRevaluation::getStatus).containsExactly(FxRevaluationStatus.POSTED,
                FxRevaluationStatus.ZERO, FxRevaluationStatus.POSTED);
        assertThat(this.stored.get(1).getTransactionId()).isNull();
        assertThat(this.stored.get(2).getPriorAdjustments()).isEqualByComparingTo("5000");
        assertThat(this.stored.get(2).getAdjustment()).isEqualByComparingTo("1000");
    }

    @Test
    void aDateBeforeAPostedRevaluationIsRefused() {
        this.movements.put(TODAY.minusDays(10), new BigDecimal("100"));
        rate(TODAY.minusDays(1), "3740");
        rate(TODAY, "3750");
        run("{}");

        assertRefused("fx.revaluation.later.revaluation.exists", () -> run("{\"asOfDate\": \"2026-10-15\"}"));
    }

    @Test
    void aFutureDateIsRefused() {
        assertRefused("fx.revaluation.future.date", () -> run("{\"asOfDate\": \"2026-10-17\"}"));
    }

    @Test
    void aMissingOrOldRateIsRefused() {
        this.movements.put(TODAY.minusDays(10), new BigDecimal("100"));
        assertRefused("fx.rate.stale", () -> run("{}"));

        this.usdRates.clear();
        assertRefused("fx.rate.missing", () -> run("{}"));

        rate(TODAY, "3750");
        assertRefused("fx.revaluation.movement.rate.missing", () -> run("{}"));
        verify(this.poster, never()).post(any(), anyLong(), anyString(), any(), anyString(), any(), any());
    }

    @Test
    void anotherCurrencyIsLeftAlone() {
        assertThat(run("{\"currencyCode\": \"EUR\"}")).containsEntry("revaluations", 0);
        assertThat(this.stored).isEmpty();
    }

    @Test
    void onlyTheLatestPostedRevaluationIsReversed() {
        this.movements.put(TODAY.minusDays(10), new BigDecimal("100"));
        rate(TODAY.minusDays(1), "3750");
        run("{\"asOfDate\": \"2026-10-15\"}");
        rate(TODAY, "3760");
        run("{}");

        assertRefused("fx.revaluation.not.latest", () -> this.service.reverse(100L, JsonCommand.from("{}")));
        this.service.reverse(101L, JsonCommand.from("{}"));

        assertThat(this.stored.get(1).getStatus()).isEqualTo(FxRevaluationStatus.REVERSED);
        assertThat(this.stored.get(1).getReversedBy()).isEqualTo(5L);
        verify(this.poster).reverse(TreasuryEventType.FX_REVALUATION_REVERSAL, 101L, "TR-FXR-101", TODAY, "Reversal of FX revaluation 101");
        assertRefused("fx.revaluation.not.posted", () -> this.service.reverse(101L, JsonCommand.from("{}")));
        assertRefused("fx.revaluation.not.found", () -> this.service.reverse(999L, JsonCommand.from("{}")));

        run("{}");
        assertThat(this.stored.getLast().getAdjustment()).as("a reversed revaluation no longer counts").isEqualByComparingTo("1000");
    }

    @Test
    void theJobRevaluesTheClosedDayAndOneFailingCurrencyDoesNotStopTheOthers() {
        final TreasuryFxRevalConfig eur = config();
        eur.setCurrencyCode("EUR");
        when(this.configs.findByActiveTrueOrderByCurrencyCodeAscGlAccountIdAsc()).thenReturn(List.of(eur, config()));
        final AppUser system = mock(AppUser.class);
        when(system.getId()).thenReturn(1L);
        when(this.users.fetchSystemUser()).thenReturn(system);
        when(this.limits.evaluate(any(), any(), anyString(), any(), any(), anyBoolean())).thenThrow(new IllegalStateException("no limits"));
        this.movements.put(TODAY.minusDays(10), new BigDecimal("100"));
        rate(TODAY.minusDays(1), "3750");

        assertThat(this.service.runClosedDay()).isEqualTo(1);

        assertThat(this.stored).singleElement().satisfies(row -> {
            assertThat(row.getRevaluationDate()).isEqualTo(TODAY.minusDays(1));
            assertThat(row.getCurrencyCode()).isEqualTo("USD");
            assertThat(row.getCreatedBy()).isEqualTo(1L);
        });
        verify(this.limits).contextFor(TODAY.minusDays(1), "UGX", null);
        verify(this.limits).contextFor(TODAY.minusDays(1), "USD", null);
    }

    @Test
    void aSettingIsCreatedThenChanged() {
        glAccount(GL, 1, false);
        glAccount(ADJUSTMENT, 1, false);
        glAccount(GAIN, TreasuryFxRevaluationService.GL_INCOME, false);
        glAccount(LOSS, TreasuryFxRevaluationService.GL_EXPENSE, false);

        this.service.updateConfig(settings("USD", ""));
        final ArgumentCaptor<TreasuryFxRevalConfig> saved = ArgumentCaptor.forClass(TreasuryFxRevalConfig.class);
        verify(this.configs).saveAndFlush(saved.capture());
        assertThat(saved.getValue().isActive()).isTrue();
        assertThat(saved.getValue().getCreatedBy()).isEqualTo(5L);

        final TreasuryFxRevalConfig existing = config();
        when(this.configs.findByGlAccountIdAndCurrencyCode(GL, "USD")).thenReturn(Optional.of(existing));
        this.service.updateConfig(settings("USD", ", \"active\": false"));
        assertThat(existing.isActive()).isFalse();
        assertThat(existing.getLastModifiedBy()).isEqualTo(5L);
    }

    @Test
    void aSettingNeedsAForeignCurrencyAndPostableAccountsOfTheRightKind() {
        assertRefused("fx.revaluation.currency.invalid", () -> this.service.updateConfig(settings("UGX", "")));
        assertRefused("fx.revaluation.currency.invalid", () -> this.service.updateConfig(settings("KES", "")));
        assertRefused("fx.revaluation.gl.account.not.found", () -> this.service.updateConfig(settings("USD", "")));
        glAccount(GL, 1, true);
        assertRefused("fx.revaluation.gl.account.not.postable", () -> this.service.updateConfig(settings("USD", "")));
        glAccount(GL, 1, false);
        glAccount(ADJUSTMENT, 1, false);
        glAccount(GAIN, 1, false);
        assertRefused("fx.revaluation.gain.not.income", () -> this.service.updateConfig(settings("USD", "")));
        glAccount(GAIN, TreasuryFxRevaluationService.GL_INCOME, false);
        glAccount(LOSS, 1, false);
        assertRefused("fx.revaluation.loss.not.expense", () -> this.service.updateConfig(settings("USD", "")));
        verify(this.configs, never()).saveAndFlush(any());
    }

    @Test
    void readsNameTheTreasuryAccountsAndFilterTheRevaluations() {
        final TreasuryAccount account = new TreasuryAccount();
        account.setCode("NOSTRO");
        account.setGlAccountId(GL);
        account.setCurrencyCode("USD");
        when(this.accounts.findAll()).thenReturn(List.of(account));
        when(this.configs.findAllByOrderByCurrencyCodeAscGlAccountIdAsc()).thenReturn(List.of(config()));
        assertThat(this.service.retrieveConfigs().getFirst().toString()).contains("NOSTRO");

        this.movements.put(TODAY.minusDays(10), new BigDecimal("100"));
        rate(TODAY, "3750");
        run("{}");
        run("{}");
        assertThat(this.service.retrieveAll(TODAY, "usd", GL, null)).extracting("id").containsExactly(101L, 100L);
        assertThat(this.service.retrieveAll(null, null, null, "posted")).extracting("id").containsExactly(100L);
        assertThat(this.service.retrieveAll(TODAY.minusDays(1), null, null, null)).isEmpty();
        assertThat(this.service.retrieveAll(null, "EUR", null, null)).isEmpty();
        assertThat(this.service.retrieveOne(100L).adjustment()).isEqualByComparingTo("5000");
    }

    private Map<String, Object> run(final String json) {
        return this.service.run(JsonCommand.from(json)).getChanges();
    }

    private List<Leg> postedLegs() {
        @SuppressWarnings("unchecked")
        final ArgumentCaptor<List<Leg>> legs = ArgumentCaptor.forClass(List.class);
        verify(this.poster).post(eq(TreasuryEventType.FX_REVALUATION), eq(100L), eq("UGX"), eq(TODAY), anyString(), any(), legs.capture());
        return legs.getValue();
    }

    private void rate(final LocalDate date, final String value) {
        final TreasuryFxRate rate = new TreasuryFxRate();
        rate.setId((long) this.usdRates.size() + 1);
        rate.setRateDate(date);
        rate.setRateType(FxRateType.MID);
        rate.setSource(FxRateSource.BOU);
        rate.setRate(new BigDecimal(value));
        this.usdRates.add(rate);
    }

    private void glAccount(final long id, final int classification, final boolean disabled) {
        when(this.lookup.findGlAccount(id)).thenReturn(Optional.of(new GlAccountInfo(id, classification, 1, disabled)));
    }

    private static JsonCommand settings(final String currency, final String more) {
        return JsonCommand.from("{\"glAccountId\": 10, \"currencyCode\": \"" + currency
                + "\", \"adjustmentGlAccountId\": 11, \"gainGlAccountId\": 12, \"lossGlAccountId\": 13" + more + "}");
    }

    private static TreasuryFxRevalConfig config() {
        final TreasuryFxRevalConfig config = new TreasuryFxRevalConfig();
        config.setId(1L);
        config.setGlAccountId(GL);
        config.setCurrencyCode("USD");
        config.setAdjustmentGlAccountId(ADJUSTMENT);
        config.setGainGlAccountId(GAIN);
        config.setLossGlAccountId(LOSS);
        config.setActive(true);
        return config;
    }

    private static void assertRefused(final String code, final org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(TreasuryWorkflowException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.treasury." + code));
    }
}
