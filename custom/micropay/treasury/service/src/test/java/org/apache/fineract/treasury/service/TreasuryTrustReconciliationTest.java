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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryTrustData;
import org.apache.fineract.treasury.deal.DealClassification;
import org.apache.fineract.treasury.deal.DealStatus;
import org.apache.fineract.treasury.deal.InstrumentKind;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountStatus;
import org.apache.fineract.treasury.domain.TreasuryAccountType;
import org.apache.fineract.treasury.domain.TreasuryCounterparty;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyRepository;
import org.apache.fineract.treasury.domain.TreasuryDeal;
import org.apache.fineract.treasury.domain.TreasuryDealRepository;
import org.apache.fineract.treasury.domain.TreasuryDealType;
import org.apache.fineract.treasury.domain.TreasuryEMoneyBalance;
import org.apache.fineract.treasury.domain.TreasuryEMoneyBalanceRepository;
import org.apache.fineract.treasury.domain.TreasuryRuleSet;
import org.apache.fineract.treasury.domain.TreasuryRun;
import org.apache.fineract.treasury.domain.TreasuryRunRepository;
import org.apache.fineract.treasury.domain.TreasuryRunTrust;
import org.apache.fineract.treasury.domain.TreasuryRunTrustLine;
import org.apache.fineract.treasury.domain.TreasuryRunTrustLineRepository;
import org.apache.fineract.treasury.domain.TreasuryRunTrustRepository;
import org.apache.fineract.treasury.domain.TreasuryTenantSetting;
import org.apache.fineract.treasury.domain.TreasuryTrustAccount;
import org.apache.fineract.treasury.domain.TreasuryTrustAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryTrustHolding;
import org.apache.fineract.treasury.domain.TreasuryTrustHoldingRepository;
import org.apache.fineract.treasury.domain.TreasuryTrustInterest;
import org.apache.fineract.treasury.domain.TreasuryTrustInterestRepository;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.liquidity.RunType;
import org.apache.fineract.treasury.trust.EMoneyCategory;
import org.apache.fineract.treasury.trust.EMoneySource;
import org.apache.fineract.treasury.trust.EMoneySourceType;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepositoryWrapper;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Worked example: e-money of 1,000 (900 of customers, 100 of agents) against 500 on demand at Bank A, a bill carried at
 * 400 of which a quarter is pledged, and a term deposit of 200 at Bank A. Eligible 500 + 300 = 800: a shortfall of 200
 * although 1,100 is held in trust, and 70% of the e-money at one bank.
 */
class TreasuryTrustReconciliationTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 10, 17);
    private static final LocalDate CLOSED_DAY = LocalDate.of(2026, 10, 16);

    private final TreasuryAccountRepository accounts = mock(TreasuryAccountRepository.class);
    private final TreasuryTrustAccountRepository trustAccounts = mock(TreasuryTrustAccountRepository.class);
    private final TreasuryTrustHoldingRepository holdings = mock(TreasuryTrustHoldingRepository.class);
    private final TreasuryEMoneyBalanceRepository emoney = mock(TreasuryEMoneyBalanceRepository.class);
    private final TreasuryRunRepository runs = mock(TreasuryRunRepository.class);
    private final TreasuryRunTrustRepository trusts = mock(TreasuryRunTrustRepository.class);
    private final TreasuryRunTrustLineRepository lines = mock(TreasuryRunTrustLineRepository.class);
    private final TreasuryTrustInterestRepository interest = mock(TreasuryTrustInterestRepository.class);
    private final TreasuryCounterpartyRepository counterparties = mock(TreasuryCounterpartyRepository.class);
    private final TreasuryDealRepository deals = mock(TreasuryDealRepository.class);
    private final TreasuryDealTypeService dealTypes = mock(TreasuryDealTypeService.class);
    private final TreasuryPledgeService pledges = mock(TreasuryPledgeService.class);
    private final TreasuryBalanceReader balances = mock(TreasuryBalanceReader.class);
    private final TreasuryTenantSettingService settings = mock(TreasuryTenantSettingService.class);
    private final TreasuryRuleSetService ruleSets = mock(TreasuryRuleSetService.class);
    private final TreasuryLimitEngine limits = mock(TreasuryLimitEngine.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final EMoneySource source = mock(EMoneySource.class);
    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final AppUserRepositoryWrapper users = mock(AppUserRepositoryWrapper.class);
    private final TreasuryTrustService service = new TreasuryTrustService(this.accounts, this.trustAccounts, this.holdings, this.emoney,
            this.runs, this.trusts, this.lines, this.interest, this.counterparties, this.deals, this.dealTypes, this.pledges, this.balances,
            this.settings, this.ruleSets, this.limits, new TreasuryFxConfig("UGX", 3), this.lookup, List.of(this.source), this.actor,
            new FromJsonHelper(), this.jdbc, this.transactions, this.users);

    private final TreasuryTenantSetting setting = new TreasuryTenantSetting();
    private final List<TreasuryRun> storedRuns = new ArrayList<>();
    private final List<TreasuryRunTrust> storedTrusts = new ArrayList<>();
    private final List<TreasuryRunTrustLine> storedLines = new ArrayList<>();
    private final List<TreasuryAccount> storedAccounts = new ArrayList<>();
    private final Map<Long, TreasuryDeal> storedDeals = new HashMap<>();
    private final List<TreasuryTrustHolding> storedHoldings = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
        when(this.actor.userId(any())).thenReturn(7L);
        when(this.lookup.organisationCurrencies()).thenReturn(List.of("UGX", "USD"));
        this.setting.setEmoneySource(EMoneySourceType.IMPORTED);
        when(this.settings.setting()).thenReturn(this.setting);
        when(this.source.type()).thenReturn(EMoneySourceType.IMPORTED);
        final Map<EMoneyCategory, BigDecimal> outstanding = new EnumMap<>(EMoneyCategory.class);
        outstanding.put(EMoneyCategory.CUSTOMER, new BigDecimal("900"));
        outstanding.put(EMoneyCategory.AGENT, new BigDecimal("100"));
        when(this.source.outstanding(CLOSED_DAY, "UGX")).thenReturn(outstanding);
        final TreasuryRuleSet ruleSet = new TreasuryRuleSet();
        ruleSet.setId(1L);
        ruleSet.setVersion(3);
        when(this.ruleSets.defaultRuleSet()).thenReturn(ruleSet);
        storeRuns();
        final TreasuryCounterparty bank = new TreasuryCounterparty();
        bank.setId(7L);
        bank.setName("Bank A");
        when(this.counterparties.findById(7L)).thenReturn(Optional.of(bank));
        when(this.accounts.findByStatusOrderByIdAsc(TreasuryAccountStatus.ACTIVE)).thenReturn(this.storedAccounts);
        when(this.accounts.findAll()).thenReturn(this.storedAccounts);
        when(this.accounts.findById(anyLong()))
                .thenAnswer(call -> this.storedAccounts.stream().filter(a -> a.getId().equals(call.getArgument(0))).findFirst());
        when(this.balances.glBalances(any(), any())).thenReturn(Map.of(5L, new BigDecimal("500")));
        when(this.holdings.findAllByOrderByIdAsc()).thenReturn(this.storedHoldings);
        when(this.holdings.findByDealId(anyLong()))
                .thenAnswer(call -> this.storedHoldings.stream().filter(h -> h.getDealId().equals(call.getArgument(0))).findFirst());
        when(this.deals.findAllById(any())).thenAnswer(call -> List.copyOf(this.storedDeals.values()));
        when(this.deals.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(this.storedDeals.get(call.<Long>getArgument(0))));
        for (final InstrumentKind kind : InstrumentKind.values()) {
            final TreasuryDealType type = new TreasuryDealType();
            type.setInstrumentKind(kind);
            when(this.dealTypes.find((long) kind.ordinal())).thenReturn(type);
        }
    }

    private void storeRuns() {
        when(this.runs.findByRunTypeAndAsOfDateAndCurrencyCode(eq(RunType.TRUST_RECON), any(), anyString()))
                .thenAnswer(call -> this.storedRuns.stream()
                        .filter(r -> r.getAsOfDate().equals(call.getArgument(1)) && r.getCurrencyCode().equals(call.getArgument(2)))
                        .toList());
        when(this.runs.findById(anyLong()))
                .thenAnswer(call -> this.storedRuns.stream().filter(r -> r.getId().equals(call.getArgument(0))).findFirst());
        when(this.runs.saveAndFlush(any())).thenAnswer(call -> {
            final TreasuryRun run = call.getArgument(0);
            if (run.getId() == null) {
                run.setId(70L + this.storedTrusts.size());
                this.storedRuns.add(run);
            }
            return run;
        });
        when(this.trusts.save(any())).thenAnswer(call -> {
            this.storedTrusts.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(this.trusts.findByRunId(anyLong()))
                .thenAnswer(call -> this.storedTrusts.stream().filter(t -> t.getRunId().equals(call.getArgument(0))).findFirst());
        when(this.lines.save(any())).thenAnswer(call -> {
            this.storedLines.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(this.lines.findByRunIdOrderByIdAsc(anyLong()))
                .thenAnswer(call -> this.storedLines.stream().filter(l -> l.getRunId().equals(call.getArgument(0))).toList());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void theWorkedExample() {
        workedExample();
        final Map<String, Object> changes = this.service.reconCommand(JsonCommand.from("{}")).getChanges();
        assertThat(changes).as("the closed day in the base currency by default").containsEntry("asOfDate", CLOSED_DAY)
                .containsEntry("currencyCode", "UGX");
        assertThat((BigDecimal) changes.get("shortfall")).isEqualByComparingTo("200");
        assertThat((BigDecimal) changes.get("coveragePercent")).isEqualByComparingTo("80");

        final TreasuryTrustData.Statement statement = this.service.statement(70L);
        assertThat(statement.trustTotal()).isEqualByComparingTo("1100");
        assertThat(statement.eligibleTotal()).isEqualByComparingTo("800");
        assertThat(statement.encumberedTotal()).isEqualByComparingTo("100");
        assertThat(statement.ineligibleTotal()).isEqualByComparingTo("200");
        assertThat(statement.difference()).isEqualByComparingTo("100");
        assertThat(statement.concentrationApplies()).isFalse();
        assertThat(statement.emoney()).containsOnlyKeys("CUSTOMER", "AGENT");
        assertThat(statement.institutions()).singleElement().satisfies(i -> {
            assertThat(i.institutionName()).isEqualTo("Bank A");
            assertThat(i.amount()).isEqualByComparingTo("700");
            assertThat(i.percentOfEmoney()).isEqualByComparingTo("70");
        });
        assertThat(statement.assets()).extracting(TreasuryTrustData.Asset::institutionName).containsExactly("Bank A",
                "Government of Uganda", "Bank A");
        final TreasuryRun run = this.storedRuns.getFirst();
        assertThat(run.getNotes()).isEqualTo("E-money from IMPORTED");
        assertThat(run.getRuleSetVersion()).isEqualTo(3);
        verify(this.limits).afterRun(run, null, 7L);

        final TreasuryTrustData.Breakdown breakdown = this.service.breakdown(null, null);
        assertThat(breakdown.byAssetType().get("DEMAND_DEPOSIT")).isEqualByComparingTo("500");
        assertThat(breakdown.byAssetType().get("TREASURY_BILL")).isEqualByComparingTo("400");
        assertThat(breakdown.rows()).hasSize(3);
        assertRefused("no.reconciliation", () -> this.service.breakdown(CLOSED_DAY.minusDays(1), "ugx"));
    }

    @Test
    void onlySettledDealsHeldOnTheDateInItsCurrencyCount() {
        account(5L, "UGX");
        hold(deal(41L, InstrumentKind.TREASURY_BILL, "400")).setStatus(DealStatus.MATURED);
        hold(deal(42L, InstrumentKind.TREASURY_BILL, "400")).setCurrencyCode("USD");
        hold(deal(43L, InstrumentKind.TREASURY_BILL, "400")).setValueDate(CLOSED_DAY.plusDays(1));
        hold(deal(44L, InstrumentKind.TREASURY_BILL, "400")).setMaturityDate(CLOSED_DAY);
        hold(deal(45L, InstrumentKind.TREASURY_BILL, "400")).setValueDate(CLOSED_DAY);
        assertThat(this.service.assets(CLOSED_DAY, "UGX", 0)).extracting(a -> a.dealId()).containsExactly(null, 45L);
    }

    @Test
    void aTrustAccountWithoutAnInstitutionIsNoted() {
        account(5L, "UGX");
        this.service.reconcile(CLOSED_DAY, "UGX", 7L);
        assertThat(this.storedRuns.getFirst().getNotes()).endsWith("a TRUST account has no institution set");
    }

    @Test
    void aRerunReplacesTheDateUntilItIsSubmittedBySomeoneElse() {
        workedExample();
        this.service.reconcile(CLOSED_DAY, "UGX", 7L);
        final TreasuryRun first = this.storedRuns.getFirst();
        this.service.reconcile(CLOSED_DAY, "UGX", 7L);
        verify(this.runs).delete(first);
        verify(this.lines).deleteByRunId(70L);
        verify(this.trusts).deleteByRunId(70L);

        assertRefused("same.user", () -> this.service.submit(71L, JsonCommand.from("{}")));
        when(this.actor.userId(any())).thenReturn(8L);
        this.service.submit(71L, JsonCommand.from("{}"));
        final TreasuryRun submitted = this.storedRuns.getLast();
        assertThat(submitted.getStatus()).isEqualTo("SUBMITTED");
        assertThat(submitted.getSubmittedBy()).isEqualTo(8L);
        assertThat(submitted.getSubmittedOnDate()).isEqualTo(BUSINESS_DATE);
        assertRefused("not.submittable", () -> this.service.submit(71L, JsonCommand.from("{}")));
        assertRefused("locked", () -> this.service.reconcile(CLOSED_DAY, "UGX", 7L));
        verify(this.runs, never()).delete(submitted);
    }

    @Test
    void whatCannotBeReconciled() {
        assertRefused("date.in.future", () -> this.service.reconCommand(JsonCommand.from("{\"asOfDate\": \"2026-10-18\"}")));
        assertRefused("no.emoney.balance", () -> this.service.reconCommand(JsonCommand.from("{\"asOfDate\": \"2026-10-01\"}")));
        assertThatThrownBy(() -> this.service.reconCommand(JsonCommand.from("{\"currencyCode\": \"ZZZ\"}")))
                .isInstanceOf(PlatformApiDataValidationException.class);
        assertRefused("run.not.found", () -> this.service.statement(99L));
        final TreasuryRun ladder = new TreasuryRun();
        ladder.setId(1L);
        ladder.setRunType(RunType.LADDER);
        this.storedRuns.add(ladder);
        assertRefused("not.a.trust.reconciliation", () -> this.service.statement(1L));
    }

    @Test
    void theJobGoesOnAfterACurrencyThatFails() {
        account(5L, "USD");
        account(6L, "UGX");
        account(8L, "UGX");
        final AppUser system = mock(AppUser.class);
        when(system.getId()).thenReturn(2L);
        when(this.users.fetchSystemUser()).thenReturn(system);
        assertThat(this.service.runClosedDay()).as("no e-money was imported in dollars").isEqualTo(1);
        verify(this.transactions, times(1)).rollback(any());
        assertThat(this.storedRuns).singleElement().satisfies(r -> {
            assertThat(r.getAsOfDate()).isEqualTo(CLOSED_DAY);
            assertThat(r.getCurrencyCode()).isEqualTo("UGX");
            assertThat(r.getCreatedBy()).isEqualTo(2L);
        });
    }

    @Test
    void theInterestOfADayIsWhatWasAccruedForItNotForTheDayBefore() {
        hold(deal(41L, InstrumentKind.TREASURY_BILL, "400"));
        when(this.jdbc.queryForList(anyString(), any(MapSqlParameterSource.class))).thenAnswer(call -> {
            // the accrual job of the closed day stores the day after it as the (excluded) end of its period
            final MapSqlParameterSource params = call.getArgument(1);
            return CLOSED_DAY.plusDays(1).equals(params.getValue("toDate"))
                    ? List.of(Map.<String, Object>of("deal_id", 41L, "interest", new BigDecimal("12.50")))
                    : List.of();
        });
        final List<TreasuryTrustInterest> saved = new ArrayList<>();
        when(this.interest.save(any())).thenAnswer(call -> {
            saved.add(call.getArgument(0));
            return call.getArgument(0);
        });
        assertThat(this.service.accrueInterest(CLOSED_DAY, "UGX")).isEqualTo(1);
        assertThat(saved).singleElement().satisfies(i -> {
            assertThat(i.getInterestDate()).isEqualTo(CLOSED_DAY);
            assertThat(i.getAmount()).isEqualByComparingTo("12.5");
        });
    }

    @Test
    void theInterestOfTheQuarterAsAnAnnualRate() {
        final TreasuryTrustInterest deal = interestRow("DEAL_ACCRUAL", "300");
        final TreasuryTrustInterest bank = interestRow("BANK_INTEREST", "160");
        final LocalDate start = LocalDate.of(2026, 10, 1);
        final LocalDate end = LocalDate.of(2026, 12, 31);
        when(this.interest.findByCurrencyCodeAndInterestDateBetweenOrderByInterestDateAscIdAsc("UGX", start, end))
                .thenReturn(List.of(deal, bank, deal));
        when(this.jdbc.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(BigDecimal.class)))
                .thenReturn(new BigDecimal("36500"));
        final TreasuryTrustData.Interest quarter = this.service.interest(null, null, null);
        assertThat(quarter.fromDate()).isEqualTo(start);
        assertThat(quarter.toDate()).isEqualTo(end);
        assertThat(quarter.days()).isEqualTo(92);
        assertThat(quarter.accrued()).isEqualByComparingTo("760");
        assertThat(quarter.bySource().get("DEAL_ACCRUAL")).isEqualByComparingTo("600");
        // 760 / 36,500 x 365 / 92 days
        assertThat(quarter.annualRatePercent()).isEqualByComparingTo("8.2609");

        when(this.jdbc.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(BigDecimal.class))).thenReturn(null);
        final TreasuryTrustData.Interest empty = this.service.interest(CLOSED_DAY, CLOSED_DAY, "usd");
        assertThat(empty.averageTrustBalance()).isNull();
        assertThat(empty.annualRatePercent()).isNull();
        assertThat(empty.accrued()).isZero();
        assertThat(empty.days()).isEqualTo(1);
    }

    @Test
    void aTrustAccountsInstitutionAndTrustee() {
        account(5L, "UGX");
        final List<TreasuryTrustAccount> details = new ArrayList<>();
        when(this.trustAccounts.saveAndFlush(any())).thenAnswer(call -> {
            details.add(call.getArgument(0));
            return call.getArgument(0);
        });
        this.service.updateTrustAccount(5L,
                JsonCommand.from("{\"bankCounterpartyId\": 7, \"trusteeName\": \" Trustees Ltd \", \"trustDeedReference\": \"TD-1\"}"));
        when(this.trustAccounts.findByTreasuryAccountId(5L)).thenReturn(Optional.of(details.getFirst()));
        this.service.updateTrustAccount(5L, JsonCommand.from("{\"trustDeedReference\": null}"));
        assertThat(this.service.accounts()).singleElement().satisfies(a -> {
            assertThat(a.bankName()).isEqualTo("Bank A");
            assertThat(a.trusteeName()).as("what is left out is kept").isEqualTo("Trustees Ltd");
            assertThat(a.trustDeedReference()).isNull();
            assertThat(a.glBalance()).isEqualByComparingTo("500");
        });
        assertThatThrownBy(() -> this.service.updateTrustAccount(5L, JsonCommand.from("{}")))
                .isInstanceOf(PlatformApiDataValidationException.class);
        assertThatThrownBy(() -> this.service.updateTrustAccount(5L, JsonCommand.from("{\"bankCounterpartyId\": 99}")))
                .isInstanceOf(PlatformApiDataValidationException.class);
        assertRefused("account.not.found", () -> this.service.updateTrustAccount(9L, JsonCommand.from("{\"trusteeName\": \"T\"}")));
        this.storedAccounts.getFirst().setAccountType(TreasuryAccountType.BANK);
        assertRefused("not.a.trust.account", () -> this.service.updateTrustAccount(5L, JsonCommand.from("{\"trusteeName\": \"T\"}")));
    }

    @Test
    void whichDealsAreHeldInTrust() {
        account(5L, "UGX");
        deal(41L, InstrumentKind.TREASURY_BILL, "400");
        deal(42L, InstrumentKind.BORROWING, "400");
        deal(43L, InstrumentKind.GOVERNMENT_BOND, "400").setCurrencyCode("USD");
        when(this.holdings.saveAndFlush(any())).thenAnswer(call -> {
            this.storedHoldings.add(call.getArgument(0));
            return call.getArgument(0);
        });
        assertRefused("deal.not.found", () -> holdInTrust(40L));
        assertRefused("not.a.trust.asset", () -> holdInTrust(42L));
        assertRefused("currency.mismatch", () -> holdInTrust(43L));
        holdInTrust(41L);
        assertRefused("already.held", () -> holdInTrust(41L));
        assertThat(this.service.holdings()).singleElement().satisfies(h -> {
            assertThat(h.assetType()).isEqualTo("TREASURY_BILL");
            assertThat(h.counterpartyName()).isEqualTo("Bank A");
        });
        this.service.deleteHolding(41L, JsonCommand.from("{}"));
        verify(this.holdings).delete(this.storedHoldings.getFirst());
        assertRefused("holding.not.found", () -> this.service.deleteHolding(42L, JsonCommand.from("{}")));
    }

    @Test
    void anImportedBalanceSentAgainReplacesTheDatesFigure() {
        final TreasuryEMoneyBalance earlier = new TreasuryEMoneyBalance();
        earlier.setAmount(BigDecimal.ONE);
        when(this.emoney.findByBalanceDateAndCurrencyCodeAndCategory(CLOSED_DAY, "UGX", EMoneyCategory.CUSTOMER))
                .thenReturn(Optional.of(earlier));
        final Map<String, Object> changes = this.service
                .importEMoney(JsonCommand.from("{\"balanceDate\": \"2026-10-16\", \"customers\": 900, \"agents\": 100, \"note\": \"n\"}"))
                .getChanges();
        assertThat(changes).containsEntry("currencyCode", "UGX").containsKeys("CUSTOMER", "AGENT").doesNotContainKey("OTHER");
        assertThat(earlier.getAmount()).isEqualByComparingTo("900");
        verify(this.emoney).save(earlier);
        verify(this.emoney, times(2)).save(any());

        when(this.emoney.findByCurrencyCodeAndBalanceDateBetweenOrderByBalanceDateAscCategoryAsc("UGX", BUSINESS_DATE.minusDays(30),
                BUSINESS_DATE)).thenReturn(List.of(earlier));
        assertThat(this.service.emoneyBalances(null, null, null)).singleElement()
                .satisfies(b -> assertThat(b.category()).isEqualTo("CUSTOMER"));
    }

    @Test
    void theListOfReconciliations() {
        workedExample();
        this.service.reconcile(CLOSED_DAY, "UGX", 7L);
        when(this.runs.findByRunTypeAndCurrencyCodeAndAsOfDateBetweenOrderByAsOfDateDescIdDesc(RunType.TRUST_RECON, "UGX",
                BUSINESS_DATE.minusDays(30), BUSINESS_DATE)).thenReturn(this.storedRuns);
        assertThat(this.service.reconciliations(null, null, null)).singleElement()
                .satisfies(r -> assertThat(r.shortfall()).isEqualByComparingTo("200"));
        assertRefused("invalid.period", () -> this.service.reconciliations(BUSINESS_DATE, CLOSED_DAY, "ugx"));
    }

    private void workedExample() {
        account(5L, "UGX");
        final TreasuryTrustAccount details = new TreasuryTrustAccount();
        details.setTreasuryAccountId(5L);
        details.setBankCounterpartyId(7L);
        when(this.trustAccounts.findAll()).thenReturn(List.of(details));
        final TreasuryDeal bill = hold(deal(41L, InstrumentKind.TREASURY_BILL, "420"));
        bill.setConsideration(new BigDecimal("390"));
        bill.setInterestAccrued(new BigDecimal("15"));
        bill.setEclAllowance(new BigDecimal("5"));
        hold(deal(42L, InstrumentKind.FIXED_DEPOSIT_PLACED, "200"));
        when(this.pledges.encumberedAmounts(any(), eq(CLOSED_DAY))).thenReturn(Map.of(41L, new BigDecimal("105")));
    }

    private void account(final long id, final String currency) {
        final TreasuryAccount account = new TreasuryAccount();
        account.setId(id);
        account.setCode("TRUST-" + id);
        account.setName("Trust");
        account.setAccountType(TreasuryAccountType.TRUST);
        account.setCurrencyCode(currency);
        this.storedAccounts.add(account);
    }

    private TreasuryDeal deal(final long id, final InstrumentKind kind, final String amount) {
        final TreasuryDeal deal = new TreasuryDeal();
        deal.setId(id);
        deal.setDealTypeId((long) kind.ordinal());
        deal.setCounterpartyId(7L);
        deal.setCurrencyCode("UGX");
        deal.setAmount(new BigDecimal(amount));
        deal.setConsideration(new BigDecimal(amount));
        deal.setAccruedInterestPurchased(BigDecimal.ZERO);
        deal.setPremium(BigDecimal.ZERO);
        deal.setDiscount(BigDecimal.ZERO);
        deal.setClassification(DealClassification.AMORTISED_COST);
        deal.setStatus(DealStatus.SETTLED);
        deal.setValueDate(CLOSED_DAY.minusDays(30));
        deal.setMaturityDate(CLOSED_DAY.plusDays(30));
        this.storedDeals.put(id, deal);
        return deal;
    }

    private TreasuryDeal hold(final TreasuryDeal deal) {
        final TreasuryTrustHolding holding = new TreasuryTrustHolding();
        holding.setDealId(deal.getId());
        holding.setTrustAccountId(5L);
        this.storedHoldings.add(holding);
        return deal;
    }

    private void holdInTrust(final long dealId) {
        this.service.createHolding(JsonCommand.from("{\"dealId\": " + dealId + ", \"trustAccountId\": 5}"));
    }

    private static TreasuryTrustInterest interestRow(final String source, final String amount) {
        final TreasuryTrustInterest row = new TreasuryTrustInterest();
        row.setInterestDate(CLOSED_DAY);
        row.setSource(source);
        row.setAmount(new BigDecimal(amount));
        return row;
    }

    private static void assertRefused(final String code, final ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(TreasuryWorkflowException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.treasury.trust." + code));
    }
}
