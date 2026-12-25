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

import static org.apache.fineract.treasury.service.StoredEntities.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryCounterpartyData;
import org.apache.fineract.treasury.data.TreasuryExposureData;
import org.apache.fineract.treasury.deal.DealStatus;
import org.apache.fineract.treasury.deal.LimitCheck;
import org.apache.fineract.treasury.domain.TreasuryCounterparty;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyRepository;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyStatus;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyType;
import org.apache.fineract.treasury.domain.TreasuryDeal;
import org.apache.fineract.treasury.domain.TreasuryDealRepository;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.serialization.TreasuryDealDataValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** Counterparties created, changed and closed, and deals checked against their limit. */
class TreasuryCounterpartyWriteTest {

    private static final String BANK = """
            {"name": "Stanbic", "shortCode": "stb", "counterpartyType": "bank", "rating": "AA-", "ratingCodeValueId": 5,
             "exposureLimit": 1000, "limitCurrencyCode": "ugx"}""";

    private final TreasuryCounterpartyRepository repository = mock(TreasuryCounterpartyRepository.class);
    private final TreasuryDealRepository deals = mock(TreasuryDealRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TreasuryFxRateService rates = mock(TreasuryFxRateService.class);
    private final TreasuryCounterpartyService service = new TreasuryCounterpartyService(new TreasuryDealDataValidator(new FromJsonHelper()),
            this.repository, this.deals, this.lookup, this.jdbc, this.rates);
    private List<TreasuryCounterparty> stored;

    @BeforeEach
    void setUp() {
        StoredEntities.setTenant();
        this.stored = StoredEntities.keep(this.repository);
        when(this.rates.baseCurrency()).thenReturn("UGX");
        when(this.rates.crossMid(anyString(), anyString(), eq(LimitFixtures.AS_OF))).thenReturn(Optional.empty());
        when(this.rates.crossMid("USD", "UGX", LimitFixtures.AS_OF)).thenReturn(Optional.of(new BigDecimal("3700.555")));
        when(this.lookup.decimalPlaces("UGX")).thenReturn(0);
        when(this.lookup.isOrganisationCurrency(anyString())).thenAnswer(call -> List.of("UGX", "USD").contains(call.getArgument(0)));
        when(this.jdbc.queryForObject(contains("m_code_value"), eq(Long.class), eq("TreasuryCounterpartyRating"), any(), eq(true)))
                .thenAnswer(call -> List.of(5L, 6L).contains(call.getArgument(3)) ? 1L : 0L);
    }

    @Test
    void aCounterpartyIsCreatedActiveWithAWarningAtEightyPercent() {
        final TreasuryCounterparty bank = create(BANK);

        assertThat(bank.getShortCode()).isEqualTo("STB");
        assertThat(bank.getName()).isEqualTo("Stanbic");
        assertThat(bank.getCounterpartyType()).isEqualTo(TreasuryCounterpartyType.BANK);
        assertThat(bank.getRating()).isEqualTo("AA-");
        assertThat(bank.getRatingCodeValueId()).isEqualTo(5L);
        assertThat(bank.getExposureLimit()).isEqualByComparingTo("1000");
        assertThat(bank.getLimitCurrencyCode()).isEqualTo("UGX");
        assertThat(bank.getWarningPercent()).isEqualByComparingTo("80");
        assertThat(bank.getStatus()).isEqualTo(TreasuryCounterpartyStatus.ACTIVE);
    }

    @Test
    void whatRefersToNothingIsRefused() {
        when(this.repository.existsByShortCode("DUP")).thenReturn(true);

        assertRefused("counterparty.duplicate.short.code", () -> create(BANK.replace("stb", "dup")));
        assertRefused("counterparty.rating.unknown", () -> create(BANK.replace(": 5", ": 7")));
        assertRefused("counterparty.currency.not.organisation.currency", () -> create(BANK.replace("ugx", "kes")));
        assertThat(this.stored).isEmpty();
    }

    @Test
    void onlyWhatDiffersIsAChange() {
        final TreasuryCounterparty bank = create(BANK);

        assertThat(update("""
                {"name": "Stanbic", "counterpartyType": "BANK", "rating": "AA-", "ratingCodeValueId": 5, "exposureLimit": 1000.00,
                 "limitCurrencyCode": "UGX", "warningPercent": 80.0}""")).isNullOrEmpty();
        assertThat(update("{\"warningPercent\": null}")).as("the warning level cannot be cleared").isNullOrEmpty();
        verify(this.repository, never()).saveAndFlush(any());

        assertThat(update("""
                {"name": "Stanbic Uganda", "counterpartyType": "other", "rating": null, "ratingCodeValueId": 6, "exposureLimit": 2000,
                 "limitCurrencyCode": "USD", "warningPercent": 90}""")).containsOnlyKeys("name", "counterpartyType", "rating",
                "ratingCodeValueId", "exposureLimit", "limitCurrencyCode", "warningPercent");
        assertThat(bank.getName()).isEqualTo("Stanbic Uganda");
        assertThat(bank.getCounterpartyType()).isEqualTo(TreasuryCounterpartyType.OTHER);
        assertThat(bank.getRating()).isNull();
        assertThat(bank.getRatingCodeValueId()).isEqualTo(6L);
        assertThat(bank.getExposureLimit()).isEqualByComparingTo("2000");
        assertThat(bank.getLimitCurrencyCode()).isEqualTo("USD");
        assertThat(bank.getWarningPercent()).isEqualByComparingTo("90");
    }

    @Test
    void aLimitCanBeTakenAwayButNotItsCurrencyAlone() {
        final TreasuryCounterparty bank = create(BANK);

        assertThat(update("{\"exposureLimit\": null, \"ratingCodeValueId\": null}")).containsOnlyKeys("exposureLimit", "ratingCodeValueId");
        assertThat(bank.getExposureLimit()).isNull();
        update("{\"exposureLimit\": 10}");
        assertRefused("counterparty.limit.currency.required", () -> update("{\"limitCurrencyCode\": null}"));
    }

    @Test
    void aCounterpartyWithOpenDealsIsNotClosed() {
        final TreasuryCounterparty bank = create(BANK);
        final List<DealStatus> open = List.of(DealStatus.CAPTURED, DealStatus.APPROVED, DealStatus.CONFIRMED, DealStatus.SETTLED);
        when(this.deals.countByCounterpartyIdAndStatusIn(eq(1L),
                argThat(asked -> asked != null && asked.size() == open.size() && asked.containsAll(open)))).thenReturn(1L, 0L);

        assertRefused("counterparty.open.deals", () -> this.service.close(1L, JsonCommand.from("{}")));
        assertThat(bank.isActive()).isTrue();

        assertThat(this.service.close(1L, JsonCommand.from("{}")).getChanges()).containsEntry("status", "CLOSED");
        assertThat(bank.isActive()).isFalse();
        assertRefused("counterparty.closed", () -> this.service.close(1L, JsonCommand.from("{}")));
        assertRefused("counterparty.closed", () -> update("{\"name\": \"x\"}"));
    }

    @Test
    void counterpartiesAreRead() {
        final TreasuryCounterparty bank = create(BANK);
        when(this.repository.findAllByOrderByNameAsc()).thenReturn(List.of(bank));

        assertThat(this.service.retrieveAll()).containsExactly(TreasuryCounterpartyData.from(bank));
        assertThat(this.service.retrieveOne(1L).shortCode()).isEqualTo("STB");
        assertRefused("counterparty.not.found", () -> this.service.retrieveOne(9L));
        assertRefused("counterparty.not.found", () -> this.service.exposure(9L));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void dealsInOtherCurrenciesAreConvertedToThatOfTheLimit() {
        final TreasuryCounterparty bank = create(BANK.replace(": 1000,", ": 50000,"));
        stored(deal(1L, "USD", "10"), deal(2L, "UGX", "1000"));

        final TreasuryExposureData exposure = this.service.exposure(1L);
        assertThat(exposure.exposure()).as("10 dollars at 3700.555, in whole shillings, and 1000").isEqualByComparingTo("38006");
        assertThat(exposure.exposureCurrencyCode()).isEqualTo("UGX");
        assertThat(exposure.utilisation()).isEqualByComparingTo("76.01");
        assertThat(exposure.limitStatus()).isEqualTo("OK");
        assertThat(exposure.currenciesWithoutRate()).isEmpty();
        assertThat(exposure.deals()).extracting(TreasuryExposureData.DealExposure::amount).containsExactly(BigDecimal.TEN,
                new BigDecimal("1000"));
        assertThat(exposure.deals().getFirst().convertedAmount()).isEqualByComparingTo("37006");

        final LimitCheck.Result shillings = this.service.check(bank, deal(null, "UGX", "3000"));
        assertThat(shillings.outcome()).isEqualTo(LimitCheck.Outcome.WARNING);
        assertThat(shillings.exposureAfter()).isEqualByComparingTo("41006");
        assertThat(shillings.exposureInDealCurrency()).isEqualByComparingTo("4000");
        final LimitCheck.Result dollars = this.service.check(bank, deal(null, "USD", "4"));
        assertThat(dollars.outcome()).isEqualTo(LimitCheck.Outcome.EXCEEDED);
        assertThat(dollars.exposureAfter()).isEqualByComparingTo("52808");
        assertThat(dollars.exposureInDealCurrency()).isEqualByComparingTo("14");
    }

    @Test
    void aDealIsRefusedWhenTheExposureCannotBeConverted() {
        final TreasuryCounterparty bank = create(BANK);
        assertRefused("counterparty.limit.rate.missing", () -> this.service.check(bank, deal(null, "EUR", "1")));

        stored(deal(1L, "EUR", "1"));
        assertRefused("counterparty.limit.rate.missing", () -> this.service.check(bank, deal(null, "UGX", "1")));
    }

    @Test
    void withoutALimitNoRateIsNeeded() {
        final TreasuryCounterparty bank = create(BANK.replace("\"exposureLimit\": 1000, ", ""));
        stored(deal(1L, "EUR", "5"), deal(2L, "USD", "6"));

        final LimitCheck.Result result = this.service.check(bank, deal(null, "EUR", "7"));

        assertThat(result.outcome()).isEqualTo(LimitCheck.Outcome.OK);
        assertThat(result.exposureAfter()).as("the deals in euro").isEqualByComparingTo("12");
    }

    @Test
    void anExposureThatCannotBeConvertedSaysSo() {
        create(BANK);
        stored(deal(1L, "EUR", "5"), deal(2L, "UGX", "600"));

        TreasuryExposureData exposure = this.service.exposure(1L);
        assertThat(exposure.currenciesWithoutRate()).containsExactly("EUR");
        assertThat(exposure.limitStatus()).isEqualTo("RATE_MISSING");
        assertThat(exposure.exposure()).isEqualByComparingTo("600");
        assertThat(exposure.utilisation()).isNull();
        assertThat(exposure.available()).isNull();
        assertThat(exposure.deals().getFirst().convertedAmount()).isNull();

        stored(deal(1L, "EUR", "5"), deal(2L, "UGX", "1001"));
        exposure = this.service.exposure(1L);
        assertThat(exposure.limitStatus()).as("the shillings alone are above it").isEqualTo("EXCEEDED");
    }

    @Test
    void withoutALimitTheExposureIsInTheCurrencyOfTheDealsOrTheBaseCurrency() {
        create(BANK.replace("\"exposureLimit\": 1000, ", ""));
        assertThat(this.service.exposure(1L).exposureCurrencyCode()).isEqualTo("UGX");

        stored(deal(1L, "EUR", "5"));
        assertThat(this.service.exposure(1L).exposureCurrencyCode()).isEqualTo("EUR");
        assertThat(this.service.exposure(1L).exposure()).isEqualByComparingTo("5");

        stored(deal(1L, "USD", "1"), deal(2L, "UGX", "1"));
        assertThat(this.service.exposure(1L).exposureCurrencyCode()).isEqualTo("UGX");
        assertThat(this.service.exposure(1L).exposure()).isEqualByComparingTo("3702");
    }

    @Test
    void aDealIsNotCountedTwiceWhenItIsCheckedAgain() {
        final TreasuryCounterparty bank = create(BANK);
        final TreasuryDeal checked = deal(8L, "UGX", "600");
        final TreasuryDeal replaced = deal(7L, "UGX", "500");
        checked.setRolledFromDealId(7L);
        when(this.deals.findByCounterpartyIdAndStatusIn(eq(1L), any())).thenReturn(List.of(checked, replaced, deal(6L, "UGX", "300")));

        final LimitCheck.Result result = this.service.check(bank, checked);

        assertThat(result.exposureAfter()).isEqualByComparingTo("900");
        assertThat(result.outcome()).isEqualTo(LimitCheck.Outcome.WARNING);
        checked.setExposureAmount(new BigDecimal("701"));
        assertThat(this.service.check(bank, checked).outcome()).isEqualTo(LimitCheck.Outcome.EXCEEDED);
    }

    @Test
    void dealsThatAddNothingAreNotListedInTheExposure() {
        create(BANK);
        when(this.deals.findByCounterpartyIdAndStatusIn(eq(1L), any()))
                .thenReturn(List.of(deal(1L, "UGX", null), deal(2L, "UGX", "0"), deal(3L, "UGX", "400")));

        final TreasuryExposureData exposure = this.service.exposure(1L);

        assertThat(exposure.exposure()).isEqualByComparingTo("400");
        assertThat(exposure.available()).isEqualByComparingTo("600");
        assertThat(exposure.deals()).extracting(TreasuryExposureData.DealExposure::dealId).containsExactly(3L);
    }

    private void stored(final TreasuryDeal... deals) {
        when(this.deals.findByCounterpartyIdAndStatusIn(eq(1L), any())).thenReturn(List.of(deals));
    }

    private TreasuryCounterparty create(final String body) {
        final Long id = this.service.create(JsonCommand.from(body)).getResourceId();
        clearInvocations(this.repository);
        return this.repository.findById(id).orElseThrow();
    }

    private Map<String, Object> update(final String body) {
        return this.service.update(1L, JsonCommand.from(body)).getChanges();
    }

    private static TreasuryDeal deal(final Long id, final String currency, final String exposure) {
        final TreasuryDeal deal = new TreasuryDeal();
        deal.setId(id);
        deal.setStatus(DealStatus.SETTLED);
        deal.setCurrencyCode(currency);
        deal.setExposureAmount(exposure == null ? null : new BigDecimal(exposure));
        return deal;
    }
}
