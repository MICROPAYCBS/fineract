/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.function.Function;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationPropertyData;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.organisation.monetary.domain.LegalTenderCaptureMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/** Each setting is read under its own name, and a missing or impossible value falls back to a safe one. */
class MicropayConfigurationServiceImplTest {

    private final GlobalConfigurationRepositoryWrapper repository = mock(GlobalConfigurationRepositoryWrapper.class);
    private final MicropayConfigurationServiceImpl service = new MicropayConfigurationServiceImpl(this.repository);

    private MicropayConfigurationServiceImpl with(final String name, final boolean enabled, final Long value) {
        when(this.repository.findOneByNameWithNotFoundDetection(name))
                .thenReturn(new GlobalConfigurationPropertyData().setEnabled(enabled).setValue(value));
        return this.service;
    }

    static Stream<Arguments> switches() {
        return Stream.of(
                of(MicropayGlobalConfigurationConstants.ENABLE_CROSS_BRANCH_SERVICING,
                        MicropayConfigurationService::isCrossBranchServicingEnabled),
                of(MicropayGlobalConfigurationConstants.PREVENT_CASHIER_OVERDRAW,
                        MicropayConfigurationService::isPreventCashierOverdrawEnabled),
                of(MicropayGlobalConfigurationConstants.REQUIRE_CASHIER_FOR_CASH_TRANSACTIONS,
                        MicropayConfigurationService::isRequireCashierForCashTransactionsEnabled),
                of(MicropayGlobalConfigurationConstants.STRUCTURED_ACCOUNT_NUMBER_FORMATS,
                        MicropayConfigurationService::isStructuredAccountNumberFormatsEnabled),
                of(MicropayGlobalConfigurationConstants.ENFORCE_STRUCTURED_GL_CODES,
                        MicropayConfigurationService::isStructuredGlCodesEnforced),
                of(MicropayGlobalConfigurationConstants.ALLOW_DIRECT_LOAN_REPAYMENTS,
                        MicropayConfigurationService::isAllowDirectLoanRepaymentsEnabled),
                of(MicropayGlobalConfigurationConstants.ENABLE_ORGANIZATION_WIDE_AUDIT_VIEW,
                        MicropayConfigurationService::isOrganizationWideAuditViewEnabled),
                of(MicropayGlobalConfigurationConstants.REQUIRE_PROHIBITED_INDUSTRY_APPROVAL,
                        MicropayConfigurationService::isProhibitedIndustryApprovalRequired));
    }

    private static Arguments of(final String name, final Function<MicropayConfigurationService, Boolean> setting) {
        return Arguments.of(name, setting);
    }

    @ParameterizedTest
    @MethodSource("switches")
    void aSwitchFollowsItsOwnSetting(final String name, final Function<MicropayConfigurationService, Boolean> setting) {
        assertThat(setting.apply(with(name, true, null))).isTrue();
        assertThat(setting.apply(with(name, false, null))).isFalse();
    }

    @Test
    void denominationsAreCapturedOnlyWhenTheSettingIsOn() {
        final GlobalConfigurationPropertyData setting = new GlobalConfigurationPropertyData().setEnabled(false)
                .setStringValue(LegalTenderCaptureMode.REQUIRED.name());
        when(this.repository
                .findOneByNameWithNotFoundDetection(MicropayGlobalConfigurationConstants.CAPTURE_LEGAL_TENDER_FOR_CASH_TRANSACTIONS))
                .thenReturn(setting);
        assertThat(this.service.retrieveLegalTenderCaptureModeForCashTransactions()).isEqualTo(LegalTenderCaptureMode.OFF);

        setting.setEnabled(true);
        assertThat(this.service.retrieveLegalTenderCaptureModeForCashTransactions()).isEqualTo(LegalTenderCaptureMode.REQUIRED);
    }

    @ParameterizedTest
    @CsvSource({ ", 6", "0, 6", "-1, 6", "8, 8" })
    void theGlCodeLengthIsSixUnlessAPositiveOneIsSet(final Long value, final int length) {
        assertThat(with(MicropayGlobalConfigurationConstants.STRUCTURED_GL_CODE_LENGTH, true, value).retrieveStructuredGlCodeLength())
                .isEqualTo(length);
    }

    @ParameterizedTest
    @CsvSource({ "false, 3, ", "true, , 1", "true, 0, 1", "true, 3, 3" })
    void activeSessionsAreUnlimitedOnlyWhenTheSettingIsOff(final boolean enabled, final Long value, final Integer limit) {
        assertThat(with(MicropayGlobalConfigurationConstants.ENFORCE_SINGLE_SESSION, enabled, value).retrieveMaxActiveSessions())
                .isEqualTo(limit);
    }

    @ParameterizedTest
    @CsvSource({ "false, 30, ", "true, , ", "true, 30, 30" })
    void dailySnapshotsAreKeptForGoodWithoutARetention(final boolean enabled, final Long value, final Integer days) {
        assertThat(with(MicropayGlobalConfigurationConstants.GL_BALANCE_SNAPSHOT_DAILY_RETENTION_DAYS, enabled, value)
                .getGlBalanceSnapshotDailyRetentionDays()).isEqualTo(days);
    }

    @ParameterizedTest
    @CsvSource({ "false, 24, 0", "true, , 0", "true, -5, 0", "true, 24, 24" })
    void aRaisedChannelLimitCoolsForTheHoursSet(final boolean enabled, final Long value, final int hours) {
        assertThat(with(MicropayGlobalConfigurationConstants.CHANNEL_LIMIT_INCREASE_COOLING_HOURS, enabled, value)
                .retrieveChannelLimitIncreaseCoolingHours()).isEqualTo(hours);
    }

    @Test
    void negativeSessionTimesFallBackToTheDefaults() {
        assertThat(with(MicropayGlobalConfigurationConstants.SESSION_IDLE_TIMEOUT_MINUTES, true, -1L).retrieveSessionIdleTimeoutMinutes())
                .isEqualTo(15);
        assertThat(with(MicropayGlobalConfigurationConstants.SESSION_IDLE_WARNING_SECONDS, true, -1L).retrieveSessionIdleWarningSeconds())
                .isEqualTo(60);
    }
}
