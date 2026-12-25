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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.treasury.data.TreasurySettingData;
import org.apache.fineract.treasury.domain.TreasurySetting;
import org.apache.fineract.treasury.domain.TreasurySettingRepository;
import org.apache.fineract.treasury.serialization.TreasuryWorkflowDataValidator;
import org.apache.fineract.treasury.service.TreasuryReferenceDataLookup.GlAccountInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The settings of a currency: created on first use, only what is sent changes, and accounts that cannot serve are
 * refused.
 */
class TreasurySettingServiceTest {

    private final TreasurySettingRepository repository = mock(TreasurySettingRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasurySettingService service = new TreasurySettingService(this.repository,
            new TreasuryWorkflowDataValidator(new FromJsonHelper()), this.lookup);

    @BeforeEach
    void setUp() {
        final List<TreasurySetting> stored = StoredEntities.keep(this.repository);
        when(this.repository.findAllByOrderByCurrencyCodeAsc()).thenReturn(stored);
        when(this.repository.findByCurrencyCode(anyString()))
                .thenAnswer(call -> stored.stream().filter(s -> s.getCurrencyCode().equals(call.getArgument(0))).findFirst());
        when(this.lookup.isOrganisationCurrency("UGX")).thenReturn(true);
        when(this.lookup.findGlAccount(any())).thenReturn(Optional.empty());
        when(this.lookup.findGlAccount(10L)).thenReturn(Optional.of(new GlAccountInfo(10L, 1, 1, false)));
        when(this.lookup.isActivePaymentType(4L)).thenReturn(true);
    }

    @Test
    void everySettingIsStoredAndOnlyWhatIsSentChanges() {
        assertThat(update("""
                {"currencyCode": "ugx", "cashInTransitGlAccountId": 10, "floatPaymentTypeId": 4, "allowInsufficientBalance": true,
                 "reconReferenceRule": false, "reconSameDateRule": false, "reconWindowRule": false, "reconWindowDays": 5,
                 "allowLimitReferral": true, "autoSettleCashflows": false, "rolloverWindowDays": 6, "stalePriceDays": 8}""")).hasSize(11);
        final TreasurySettingData all = this.service.retrieveSettings().getFirst();
        assertThat(all).isEqualTo(new TreasurySettingData(1L, "UGX", 10L, 4L, true, false, false, false, 5, true, false, 6, 8));

        assertThat(update("{\"currencyCode\": \"UGX\", \"stalePriceDays\": 9, \"rolloverWindowDays\": 6}"))
                .isEqualTo(Map.of("stalePriceDays", 9));
        assertThat(this.service.retrieveSettings())
                .containsExactly(new TreasurySettingData(1L, "UGX", 10L, 4L, true, false, false, false, 5, true, false, 6, 9));

        assertThat(update("{\"currencyCode\": \"UGX\", \"stalePriceDays\": 9}")).isNull();
        verify(this.repository, times(2)).saveAndFlush(any());
    }

    @Test
    void anAccountIsClearedWithNull() {
        update("{\"currencyCode\": \"UGX\", \"cashInTransitGlAccountId\": 10, \"floatPaymentTypeId\": 4}");
        assertThat(this.service.requireCashInTransitGlAccount("UGX")).isEqualTo(10L);
        assertThat(this.service.requireFloatPaymentType("UGX")).isEqualTo(4L);

        update("{\"currencyCode\": \"UGX\", \"cashInTransitGlAccountId\": null, \"floatPaymentTypeId\": null}");
        StoredEntities.assertRefused("setting.cash.in.transit.not.set", () -> this.service.requireCashInTransitGlAccount("UGX"));
        StoredEntities.assertRefused("setting.float.payment.type.not.set", () -> this.service.requireFloatPaymentType("UGX"));
    }

    @Test
    void cashInTransitNeedsAnEnabledAssetDetailAccount() {
        when(this.lookup.findGlAccount(20L)).thenReturn(Optional.of(new GlAccountInfo(20L, 2, 1, false)));
        when(this.lookup.findGlAccount(21L)).thenReturn(Optional.of(new GlAccountInfo(21L, 1, 2, false)));
        when(this.lookup.findGlAccount(22L)).thenReturn(Optional.of(new GlAccountInfo(22L, 1, 1, true)));
        for (final int unfit : new int[] { 20, 21, 22 }) {
            StoredEntities.assertRefused("setting.gl.account.not.asset.detail",
                    () -> update("{\"currencyCode\": \"UGX\", \"cashInTransitGlAccountId\": " + unfit + "}"));
        }
        StoredEntities.assertRefused("setting.gl.account.not.found",
                () -> update("{\"currencyCode\": \"UGX\", \"cashInTransitGlAccountId\": 99}"));
        verify(this.repository, never()).saveAndFlush(any());
    }

    @Test
    void agentFloatsNeedAnActivePaymentTypeThatIsNotCash() {
        StoredEntities.assertRefused("setting.payment.type.not.found",
                () -> update("{\"currencyCode\": \"UGX\", \"floatPaymentTypeId\": 5}"));
        when(this.lookup.isCashPaymentType(4L)).thenReturn(true);
        StoredEntities.assertRefused("setting.payment.type.is.cash",
                () -> update("{\"currencyCode\": \"UGX\", \"floatPaymentTypeId\": 4}"));
    }

    @Test
    void aCurrencyWithoutSettingsHasTheDefaults() {
        final TreasurySetting defaults = this.service.settingsFor("USD");
        assertThat(defaults.getCurrencyCode()).isEqualTo("USD");
        assertThat(defaults.isAllowInsufficientBalance()).isFalse();
        assertThat(defaults.getReconWindowDays()).isEqualTo(3);
        StoredEntities.assertRefused("setting.currency.not.organisation.currency",
                () -> update("{\"currencyCode\": \"USD\", \"stalePriceDays\": 9}"));
    }

    private Map<String, Object> update(final String json) {
        return this.service.updateSettings(JsonCommand.from(json)).getChanges();
    }
}
