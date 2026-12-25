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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryTenantSettingData;
import org.apache.fineract.treasury.domain.TreasuryTenantSetting;
import org.apache.fineract.treasury.domain.TreasuryTenantSettingRepository;
import org.apache.fineract.treasury.serialization.TreasuryFxDataValidator;
import org.apache.fineract.treasury.setup.ClientType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** The institution's own treasury settings over the deployment defaults. */
class TreasuryTenantSettingServiceTest {

    private static final long USER = 5L;

    private final TreasuryTenantSettingRepository repository = mock(TreasuryTenantSettingRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TreasuryFxConfig fxConfig = new TreasuryFxConfig("UGX", 3, this.repository);
    private final TreasuryTenantSettingService service = new TreasuryTenantSettingService(this.repository, this.fxConfig,
            new TreasuryFxDataValidator(new FromJsonHelper()), this.lookup, this.actor, this.jdbc);
    private List<TreasuryTenantSetting> stored;

    @BeforeEach
    void setUp() {
        StoredEntities.setTenant();
        when(this.actor.userId(any())).thenReturn(USER);
        when(this.lookup.organisationCurrencies()).thenReturn(List.of("UGX", "USD"));
        this.stored = StoredEntities.keep(this.repository);
        when(this.repository.findFirstByOrderByIdAsc()).thenAnswer(call -> this.stored.stream().findFirst());
        // every GL account and savings product exists; no revaluation or capital in another currency
        when(this.jdbc.queryForObject(anyString(), eq(Integer.class), any())).thenReturn(1);
        inAnotherCurrency(0, 0);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void theDefaultsApplyUntilASettingIsMadeAndAgainOnceItIsCleared() {
        TreasuryTenantSettingData data = this.service.retrieve();
        assertThat(data.baseCurrency()).isEqualTo("UGX");
        assertThat(data.fxMaxRateAgeDays()).isEqualTo(3);
        assertThat(data.nopCapitalBasis()).isEqualTo("PRECEDING_QUARTER");
        assertThat(data.emoneySource()).isEqualTo("FINERACT_SAVINGS");
        assertThat(this.service.clientType()).isEmpty();

        assertThat(update("""
                {"baseCurrency": "usd", "fxMaxRateAgeDays": 0, "nopCapitalBasis": "LATEST", "clientType": "PSP",
                 "emoneySource": "IMPORTED", "trustInterestGlAccountId": 9}""")).hasSize(6);
        data = this.service.retrieve();
        assertThat(data.baseCurrency()).isEqualTo("USD");
        assertThat(data.fxMaxRateAgeDays()).isZero();
        assertThat(data.nopCapitalBasis()).isEqualTo("LATEST");
        assertThat(data.emoneySource()).isEqualTo("IMPORTED");
        assertThat(data.trustInterestGlAccountId()).isEqualTo(9L);
        assertThat(this.service.clientType()).contains(ClientType.PSP);
        assertThat(this.stored.getFirst().getLastModifiedBy()).isEqualTo(USER);

        update("""
                {"baseCurrency": null, "fxMaxRateAgeDays": null, "nopCapitalBasis": null, "clientType": null,
                 "emoneySource": null, "trustInterestGlAccountId": null}""");
        data = this.service.retrieve();
        assertThat(data.baseCurrency()).isEqualTo("UGX");
        assertThat(data.fxMaxRateAgeDays()).isEqualTo(3);
        assertThat(data.trustInterestGlAccountId()).isNull();
        assertThat(this.service.clientType()).isEmpty();
        assertThat(this.stored).hasSize(1);
    }

    @Test
    void nothingIsSavedWhenNothingChanges() {
        update("{\"fxMaxRateAgeDays\": 5}");
        assertThat(update("{\"fxMaxRateAgeDays\": 5}")).isNull();
        verify(this.repository, times(1)).saveAndFlush(any());
    }

    @Test
    void theBaseCurrencyCannotChangeWhileFiguresAreKeptInIt() {
        inAnotherCurrency(1, 0);
        StoredEntities.assertRefused("tenant.setting.base.currency.in.use", () -> update("{\"baseCurrency\": \"USD\"}"));
        inAnotherCurrency(0, 1);
        StoredEntities.assertRefused("tenant.setting.base.currency.in.use", () -> update("{\"baseCurrency\": \"USD\"}"));
        // naming the default outright changes nothing in effect
        assertThat(update("{\"baseCurrency\": \"UGX\"}")).containsEntry("baseCurrency", "UGX");
    }

    @Test
    void theEMoneyProductsOfEachCategory() {
        update("{\"emoneyCustomerProductIds\": [1, 2, 2], \"emoneyAgentProductIds\": [3]}");
        final TreasuryTenantSettingData data = this.service.retrieve();
        assertThat(data.emoneyCustomerProductIds()).containsExactly(1L, 2L);
        assertThat(data.emoneyAgentProductIds()).containsExactly(3L);
        assertThat(data.emoneyOtherProductIds()).isEmpty();
    }

    @Test
    void aProductSitsInOneCategoryOnly() {
        assertThatThrownBy(() -> update("{\"emoneyCustomerProductIds\": [1], \"emoneyAgentProductIds\": [1]}"))
                .isInstanceOf(PlatformApiDataValidationException.class);

        update("{\"emoneyCustomerProductIds\": [1, 2]}");
        StoredEntities.assertRefused("tenant.setting.emoney.product.in.two.categories", () -> update("{\"emoneyAgentProductIds\": [2]}"));
    }

    @Test
    void aProductMovesWhenBothCategoriesAreSent() {
        update("{\"emoneyCustomerProductIds\": [1, 2]}");
        update("{\"emoneyCustomerProductIds\": [1], \"emoneyAgentProductIds\": [2]}");
        assertThat(this.service.retrieve().emoneyCustomerProductIds()).containsExactly(1L);
        assertThat(this.service.retrieve().emoneyAgentProductIds()).containsExactly(2L);
    }

    @Test
    void whatDoesNotExistIsRefused() {
        when(this.jdbc.queryForObject(anyString(), eq(Integer.class), any())).thenReturn(0);
        StoredEntities.assertRefused("tenant.setting.savings.product.not.found", () -> update("{\"emoneyOtherProductIds\": [77]}"));
        StoredEntities.assertRefused("tenant.setting.gl.account.not.found", () -> update("{\"trustInterestGlAccountId\": 77}"));
        verify(this.repository, never()).saveAndFlush(any());
    }

    @Test
    void theTemplateSetsTheClientTypeOnTheSameRow() {
        update("{\"fxMaxRateAgeDays\": 5}");
        this.service.setClientType(ClientType.BANK, 8L);
        assertThat(this.stored).hasSize(1);
        assertThat(this.service.setting().getClientType()).isEqualTo(ClientType.BANK);
        assertThat(this.service.setting().getFxMaxRateAgeDays()).isEqualTo(5);
        assertThat(this.service.setting().getLastModifiedBy()).isEqualTo(8L);
    }

    private Map<String, Object> update(final String json) {
        return this.service.update(JsonCommand.from(json)).getChanges();
    }

    private void inAnotherCurrency(final int revaluations, final int capital) {
        when(this.jdbc.queryForObject(contains("m_treasury_fx_revaluation"), eq(Integer.class), any())).thenReturn(revaluations);
        when(this.jdbc.queryForObject(contains("m_treasury_core_capital"), eq(Integer.class), any())).thenReturn(capital);
    }
}
