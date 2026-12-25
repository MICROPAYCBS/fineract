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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryFxRateData;
import org.apache.fineract.treasury.domain.TreasuryFxRate;
import org.apache.fineract.treasury.domain.TreasuryFxRateRepository;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.fx.FxRateSource;
import org.apache.fineract.treasury.fx.FxRateStatus;
import org.apache.fineract.treasury.fx.FxRateType;
import org.apache.fineract.treasury.serialization.TreasuryFxDataValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TreasuryFxRateServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 16);

    private final TreasuryFxRateRepository repository = mock(TreasuryFxRateRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasuryFxRateService service = new TreasuryFxRateService(new TreasuryFxDataValidator(new FromJsonHelper()),
            mock(TreasuryActor.class), this.repository, new TreasuryFxConfig("UGX", 3), this.lookup);
    private final List<TreasuryFxRate> stored = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        when(this.lookup.isOrganisationCurrency("USD")).thenReturn(true);
        when(this.lookup.organisationCurrencies()).thenReturn(List.of("UGX", "USD"));
        when(this.repository.saveAndFlush(any())).thenAnswer(call -> {
            final TreasuryFxRate rate = call.getArgument(0);
            if (rate.getId() == null) {
                rate.setId((long) this.stored.size() + 1);
                this.stored.add(rate);
            }
            return rate;
        });
        when(this.repository.findAll()).thenAnswer(call -> List.copyOf(this.stored));
        when(this.repository.findById(any()))
                .thenAnswer(call -> this.stored.stream().filter(r -> r.getId().equals(call.getArgument(0))).findFirst());
        when(this.repository.findByBaseCurrencyAndQuoteCurrencyAndStatusOrderByRateDateAscIdAsc("UGX", "USD", FxRateStatus.ACTIVE))
                .thenAnswer(call -> this.stored.stream().filter(r -> r.getStatus() == FxRateStatus.ACTIVE).toList());
        when(this.repository.findByBaseCurrencyAndQuoteCurrencyAndRateDateAndRateTypeAndSourceAndStatus(any(), any(), any(), any(), any(),
                any()))
                .thenAnswer(call -> this.stored.stream()
                        .filter(r -> r.getQuoteCurrency().equals(call.getArgument(1)) && r.getRateDate().equals(call.getArgument(2))
                                && r.getRateType() == call.getArgument(3) && r.getSource() == call.getArgument(4)
                                && r.getStatus() == call.getArgument(5))
                        .toList());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aSecondRateOfTheSameDayReplacesTheFirst() {
        create("2026-10-15", "3700", "");
        create("2026-10-15", "3710", "");

        assertThat(this.stored.get(0).getStatus()).isEqualTo(FxRateStatus.SUPERSEDED);
        assertThat(this.stored.get(0).getSupersededBy()).isEqualTo(2L);
        assertThat(this.service.mid("USD", TODAY).orElseThrow().rate()).isEqualByComparingTo("3710");
    }

    @Test
    void aRateOfAnotherSourceOrTypeStandsBesideItAndTheOfficialOneWins() {
        create("2026-10-15", "3700", ", \"source\": \"BOU\"");
        create("2026-10-15", "3710", "");
        create("2026-10-15", "3650", ", \"rateType\": \"BUY\"");

        assertThat(this.stored).allSatisfy(r -> assertThat(r.getStatus()).isEqualTo(FxRateStatus.ACTIVE));
        assertThat(this.service.closingMid("USD", TODAY).rate()).isEqualByComparingTo("3700");
        assertThat(this.service.retrieve("UGX/USD", TODAY, null, null)).extracting(TreasuryFxRateData::rateType).containsExactly("MID",
                "BUY");
    }

    @Test
    void aBatchIsStoredWholeAndReplacesWithinItself() {
        this.service.create(JsonCommand.from(
                "{\"rates\": [{\"quoteCurrency\": \"USD\", \"rateDate\": \"2026-10-14\", \"rate\": 3690}, {\"quoteCurrency\": \"USD\","
                        + " \"rateDate\": \"2026-10-14\", \"rate\": 3695}]}"));

        assertThat(this.stored).extracting(TreasuryFxRate::getStatus).containsExactly(FxRateStatus.SUPERSEDED, FxRateStatus.ACTIVE);
    }

    @Test
    void ratesOutsideTheRulesAreRefused() {
        assertRefused("base.currency.differs", () -> create("2026-10-15", "3700", ", \"baseCurrency\": \"KES\""));
        assertRefused("future.date", () -> create("2026-10-17", "3700", ""));
        assertRefused("quote.is.base",
                () -> this.service.create(JsonCommand.from("{\"quoteCurrency\": \"UGX\", \"rateDate\": \"2026-10-15\", \"rate\": 1}")));
        assertRefused("currency.invalid",
                () -> this.service.create(JsonCommand.from("{\"quoteCurrency\": \"KES\", \"rateDate\": \"2026-10-15\", \"rate\": 28}")));
        assertThat(this.stored).isEmpty();
    }

    @Test
    void aCancelledRateIsNoLongerUsedAndCannotBeCancelledAgain() {
        create("2026-10-14", "3700", "");
        create("2026-10-15", "3710", "");

        this.service.cancel(2L, JsonCommand.from("{}"));

        assertThat(this.service.closingMid("USD", TODAY).rate()).isEqualByComparingTo("3700");
        assertRefused("not.active", () -> this.service.cancel(2L, JsonCommand.from("{}")));
        assertRefused("not.found", () -> this.service.cancel(9L, JsonCommand.from("{}")));
    }

    @Test
    void theClosingRateMayBeAtMostTheSetNumberOfDaysOld() {
        create("2026-10-13", "3700", "");

        assertThat(this.service.closingMid("USD", TODAY).rate()).isEqualByComparingTo("3700");
        assertRefused("stale", () -> this.service.closingMid("USD", TODAY.plusDays(1)));
        assertRefused("missing", () -> this.service.closingMid("USD", LocalDate.of(2026, 10, 12)));
    }

    @Test
    void aPeriodListsEveryRateNewestFirst() {
        create("2026-10-13", "3700", "");
        create("2026-10-14", "3705", "");
        create("2026-10-15", "3710", "");
        create("2026-10-15", "3711", "");

        assertThat(this.service.retrieve(null, null, LocalDate.of(2026, 10, 14), null)).extracting(TreasuryFxRateData::id)
                .containsExactly(4L, 3L, 2L);
        assertThat(this.service.retrieve("usd", null, null, LocalDate.of(2026, 10, 14))).extracting(TreasuryFxRateData::id)
                .containsExactly(2L, 1L);
        assertThat(this.service.retrieve("UGX", null, null, null)).isEmpty();
    }

    private void create(final String date, final String rate, final String more) {
        this.service
                .create(JsonCommand.from("{\"quoteCurrency\": \"USD\", \"rateDate\": \"" + date + "\", \"rate\": " + rate + more + "}"));
    }

    private static void assertRefused(final String code, final org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(TreasuryWorkflowException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.treasury.fx.rate." + code));
    }

    @Test
    void oneCurrencyIsWorthAnotherThroughTheBaseCurrency() {
        when(this.repository.findByBaseCurrencyAndQuoteCurrencyAndStatusOrderByRateDateAscIdAsc(eq("UGX"), any(), eq(FxRateStatus.ACTIVE)))
                .thenAnswer(call -> "USD".equals(call.getArgument(1)) ? List.of(mid("3700", 30), mid("9999", -1))
                        : "KES".equals(call.getArgument(1)) ? List.of(mid("37", 0)) : List.of());

        assertThat(this.service.crossMid("USD", "UGX", TODAY).orElseThrow()).as("however old").isEqualByComparingTo("3700");
        assertThat(this.service.crossMid("USD", "KES", TODAY).orElseThrow()).isEqualByComparingTo("100");
        assertThat(this.service.crossMid("KES", "USD", TODAY).orElseThrow()).isEqualByComparingTo("0.01");
        assertThat(this.service.crossMid("EUR", "EUR", TODAY).orElseThrow()).as("needs no rate").isEqualByComparingTo("1");
        assertThat(this.service.crossMid("EUR", "UGX", TODAY)).isEmpty();
        assertThat(this.service.crossMid("UGX", "EUR", TODAY)).isEmpty();
    }

    private static TreasuryFxRate mid(final String value, final int daysAgo) {
        final TreasuryFxRate rate = new TreasuryFxRate();
        rate.setId(1L);
        rate.setRateDate(TODAY.minusDays(daysAgo));
        rate.setRateType(FxRateType.MID);
        rate.setSource(FxRateSource.BOU);
        rate.setRate(new BigDecimal(value));
        return rate;
    }
}
