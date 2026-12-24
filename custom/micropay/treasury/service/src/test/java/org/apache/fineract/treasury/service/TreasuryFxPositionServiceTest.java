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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryConsolidatedLadderData;
import org.apache.fineract.treasury.data.TreasuryFxPositionData;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountStatus;
import org.apache.fineract.treasury.domain.TreasuryCoreCapital;
import org.apache.fineract.treasury.domain.TreasuryCoreCapitalRepository;
import org.apache.fineract.treasury.domain.TreasuryRun;
import org.apache.fineract.treasury.domain.TreasuryRunLine;
import org.apache.fineract.treasury.domain.TreasuryRunLineRepository;
import org.apache.fineract.treasury.domain.TreasuryRunRepository;
import org.apache.fineract.treasury.fx.FxRateSource;
import org.apache.fineract.treasury.fx.FxRateType;
import org.apache.fineract.treasury.fx.FxRates;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;
import org.apache.fineract.treasury.liquidity.RunType;
import org.apache.fineract.treasury.serialization.TreasuryFxDataValidator;
import org.apache.fineract.treasury.service.TreasuryBalanceReader.Pending;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

class TreasuryFxPositionServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 16);

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryFxRateService rates = mock(TreasuryFxRateService.class);
    private final TreasuryCoreCapitalRepository capitals = mock(TreasuryCoreCapitalRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasuryAccountRepository accounts = mock(TreasuryAccountRepository.class);
    private final TreasuryBalanceReader balances = mock(TreasuryBalanceReader.class);
    private final TreasuryRunRepository runs = mock(TreasuryRunRepository.class);
    private final TreasuryRunLineRepository lines = mock(TreasuryRunLineRepository.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final TreasuryFxPositionService service = new TreasuryFxPositionService(new TreasuryFxDataValidator(new FromJsonHelper()),
            this.actor, this.rates, new TreasuryFxConfig("UGX", 3), this.capitals, this.lookup, this.accounts, this.balances, this.runs,
            this.lines, this.jdbc);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        when(this.lookup.organisationCurrencies()).thenReturn(List.of("EUR", "UGX", "USD"));
        when(this.lookup.decimalPlaces("UGX")).thenReturn(0);
        when(this.rates.mid(any(), any())).thenReturn(Optional.empty());
        rate("USD", "3700", TODAY);
        rate("EUR", "4000", TODAY.minusDays(9));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void eachCurrencyIsLongOrShortAndTheAggregateTakesTheLargerSide() {
        gl(List.of(row("USD", 1, "1500"), row("USD", 2, "-500"), row("EUR", 1, "100"), row("EUR", 2, "-300"), row("KES", 1, "50")));
        final TreasuryCoreCapital capital = new TreasuryCoreCapital();
        capital.setEffectiveDate(LocalDate.of(2026, 6, 30));
        capital.setAmount(new BigDecimal("37000000"));
        when(this.capitals.findAllByOrderByEffectiveDateAscIdAsc()).thenReturn(List.of(capital));

        final TreasuryFxPositionData data = this.service.positions(null, null);

        final TreasuryFxPositionData.Currency usd = currency(data, "USD");
        assertThat(usd.assets()).isEqualByComparingTo("1500");
        assertThat(usd.liabilities()).isEqualByComparingTo("500");
        assertThat(usd.netBase()).isEqualByComparingTo("3700000");
        assertThat(usd.side()).isEqualTo("LONG");
        assertThat(usd.nopPercent()).isEqualByComparingTo("10");
        assertThat(usd.rateStale()).isFalse();
        final TreasuryFxPositionData.Currency eur = currency(data, "EUR");
        assertThat(eur.netBase()).isEqualByComparingTo("-800000");
        assertThat(eur.side()).isEqualTo("SHORT");
        assertThat(eur.rateStale()).as("nine days old").isTrue();
        final TreasuryFxPositionData.Currency kes = currency(data, "KES");
        assertThat(kes.netPosition()).isEqualByComparingTo("50");
        assertThat(kes.netBase()).as("no rate").isNull();
        assertThat(kes.side()).isNull();
        assertThat(currency(data, "UGX").side()).isEqualTo("FLAT");
        assertThat(data.sumOfLongs()).isEqualByComparingTo("3700000");
        assertThat(data.sumOfShorts()).isEqualByComparingTo("800000");
        assertThat(data.aggregateNop()).isEqualByComparingTo("3700000");
        assertThat(data.aggregateNopPercent()).isEqualByComparingTo("10");
        assertThat(data.asOfDate()).isEqualTo(TODAY);
    }

    @Test
    void anOfficeSeesItsOwnPendingTransfers() {
        when(this.accounts.findByStatusOrderByIdAsc(TreasuryAccountStatus.ACTIVE)).thenReturn(List.of(account(1L, 2L), account(2L, 3L)));
        when(this.balances.pending(List.of(1L), TODAY)).thenReturn(Map.of(1L, new Pending(new BigDecimal("7"), new BigDecimal("4"))));

        final TreasuryFxPositionData data = this.service.positions(TODAY, 2L);

        assertThat(currency(data, "USD").pendingIn()).isEqualByComparingTo("7");
        assertThat(currency(data, "USD").pendingOut()).isEqualByComparingTo("4");
        assertThat(currency(data, "EUR").pendingIn()).isEqualByComparingTo("0");
        assertThat(data.coreCapital()).isNull();
        assertThat(data.aggregateNopPercent()).isNull();
    }

    @Test
    void coreCapitalIsStoredInTheBaseCurrency() {
        when(this.actor.userId(any())).thenReturn(5L);

        this.service.createCoreCapital(JsonCommand.from("{\"effectiveDate\": \"2026-09-30\", \"amount\": 1000000}"));

        final ArgumentCaptor<TreasuryCoreCapital> saved = ArgumentCaptor.forClass(TreasuryCoreCapital.class);
        verify(this.capitals).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getCurrencyCode()).isEqualTo("UGX");
        assertThat(saved.getValue().getEffectiveDate()).isEqualTo(LocalDate.of(2026, 9, 30));
        when(this.capitals.findAllByOrderByEffectiveDateAscIdAsc()).thenReturn(List.of(saved.getValue()));
        assertThat(this.service.retrieveCoreCapital().getFirst().amount()).isEqualByComparingTo("1000000");
        assertThat(this.service.coreCapital(LocalDate.of(2026, 9, 29))).isEmpty();
    }

    @Test
    void theConsolidatedLadderAddsTheLatestRunOfEachCurrencyInBase() {
        when(this.runs.findByRunTypeAndAsOfDateAndCurrencyCode(RunType.LADDER, TODAY, "USD"))
                .thenReturn(List.of(run(1L, null), run(3L, null), run(4L, 9L)));
        when(this.runs.findByRunTypeAndAsOfDateAndCurrencyCode(RunType.LADDER, TODAY, "UGX")).thenReturn(List.of(run(2L, null)));
        when(this.lines.findByRunIdOrderByBucketSeqAscIdAsc(3L))
                .thenReturn(List.of(line(1, "ON", LadderSourceCode.TOTAL, "10", "4"), line(1, "ON", LadderSourceCode.LOANS, "10", "4"),
                        line(2, "D2_8", LadderSourceCode.TOTAL, "0", "5")));
        when(this.lines.findByRunIdOrderByBucketSeqAscIdAsc(2L))
                .thenReturn(List.of(line(1, "ON", LadderSourceCode.TOTAL, "1000", "0")));

        final TreasuryConsolidatedLadderData data = this.service.consolidatedLadder(null, null);

        assertThat(data.currencies()).extracting(TreasuryConsolidatedLadderData.CurrencyRun::runId).containsExactly(null, 2L, 3L);
        assertThat(data.currencies().getFirst().note()).contains("No ladder run");
        assertThat(data.buckets()).extracting(TreasuryConsolidatedLadderData.Bucket::code).containsExactly("ON", "D2_8");
        assertThat(data.buckets().get(0).inflowBase()).isEqualByComparingTo("38000");
        assertThat(data.buckets().get(0).netBase()).isEqualByComparingTo("23200");
        assertThat(data.buckets().get(1).cumulativeBase()).isEqualByComparingTo("4700");
    }

    private void rate(final String currency, final String value, final LocalDate date) {
        when(this.rates.mid(eq(currency), any()))
                .thenReturn(Optional.of(new FxRates.Rate(1L, date, FxRateType.MID, FxRateSource.BOU, new BigDecimal(value))));
    }

    private void gl(final List<Object[]> rows) {
        doAnswer(call -> {
            final RowCallbackHandler handler = call.getArgument(2);
            for (final Object[] values : rows) {
                final ResultSet rs = mock(ResultSet.class);
                when(rs.getString("currency_code")).thenReturn((String) values[0]);
                when(rs.getInt("classification_enum")).thenReturn((Integer) values[1]);
                when(rs.getBigDecimal("dc")).thenReturn(new BigDecimal((String) values[2]));
                handler.processRow(rs);
            }
            return null;
        }).when(this.jdbc).query(contains("acc_gl_journal_entry"), any(SqlParameterSource.class), any(RowCallbackHandler.class));
    }

    private static Object[] row(final String currency, final int classification, final String debitLessCredit) {
        return new Object[] { currency, classification, debitLessCredit };
    }

    private static TreasuryFxPositionData.Currency currency(final TreasuryFxPositionData data, final String code) {
        return data.currencies().stream().filter(c -> c.currencyCode().equals(code)).findFirst().orElseThrow();
    }

    private static TreasuryAccount account(final Long id, final Long officeId) {
        final TreasuryAccount account = new TreasuryAccount();
        account.setId(id);
        account.setOfficeId(officeId);
        account.setCurrencyCode("USD");
        return account;
    }

    private static TreasuryRun run(final Long id, final Long officeId) {
        final TreasuryRun run = new TreasuryRun();
        run.setId(id);
        run.setOfficeId(officeId);
        return run;
    }

    private static TreasuryRunLine line(final int seq, final String bucket, final LadderSourceCode source, final String in,
            final String out) {
        final TreasuryRunLine line = new TreasuryRunLine();
        line.setBucketSeq(seq);
        line.setBucketCode(bucket);
        line.setSource(source);
        line.setInflow(new BigDecimal(in));
        line.setOutflow(new BigDecimal(out));
        return line;
    }
}
