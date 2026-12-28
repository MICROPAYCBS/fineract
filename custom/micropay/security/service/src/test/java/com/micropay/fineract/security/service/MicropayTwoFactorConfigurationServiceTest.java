/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.security.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.data.OTPDeliveryMethod;
import org.apache.fineract.infrastructure.security.data.OTPRequest;
import org.apache.fineract.infrastructure.security.domain.TwoFactorConfiguration;
import org.apache.fineract.infrastructure.security.domain.TwoFactorConfigurationRepository;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MicropayTwoFactorConfigurationServiceTest {

    @Mock
    private TwoFactorConfigurationRepository repository;

    private final FromJsonHelper json = new FromJsonHelper();
    private final Map<String, TwoFactorConfiguration> stored = new HashMap<>();
    private MicropayTwoFactorConfigurationServiceImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(FineractPlatformTenant.builder().id(1L).tenantIdentifier("default").name("default").timezoneId("UTC").build());
        this.service = new MicropayTwoFactorConfigurationServiceImpl(this.repository);
        lenient().when(this.repository.findByName(any())).thenAnswer(call -> this.stored.get(call.<String>getArgument(0)));
        lenient().when(this.repository.save(any(TwoFactorConfiguration.class))).thenAnswer(call -> {
            final TwoFactorConfiguration saved = call.getArgument(0);
            this.stored.put(saved.getName(), saved);
            return saved;
        });
        store("otp-delivery-method", "email");
        store("otp-delivery-email-enable", "true");
        store("otp-delivery-sms-enable", "false");
        store("otp-delivery-email-subject", "Code");
        store("otp-token-length", "5");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void choosingADeliveryMethodSwitchesTheOthersOff() {
        assertThat(update("{\"otp-delivery-method\":\" SMS \"}"))
                .isEqualTo(Map.of("otp-delivery-method", "sms", "otp-delivery-email-enable", false, "otp-delivery-sms-enable", true));
        assertThat(this.service.isSMSEnabled()).isTrue();
        assertThat(this.service.isEmailEnabled()).isFalse();

        update("{\"otp-delivery-method\":\"totp\"}");
        assertThat(this.service.isTotpDeliveryEnabled()).isTrue();
        assertThat(value("otp-delivery-email-enable")).isEqualTo("false");
        assertThat(value("otp-delivery-sms-enable")).isEqualTo("false");
    }

    /** They follow the delivery method, so that two methods can never be on together. */
    @Test
    void theEnableFlagsCannotBeSetDirectly() {
        assertThat(update("{\"otp-delivery-sms-enable\":true}")).isEmpty();
        assertThat(value("otp-delivery-sms-enable")).isEqualTo("false");
        verify(this.repository, never()).flush();
    }

    @Test
    void onlyChangedTextsAndNumbersAreSaved() {
        assertThat(update("{\"otp-delivery-email-subject\":\"Your code\",\"otp-token-length\":6}"))
                .isEqualTo(Map.of("otp-delivery-email-subject", "Your code", "otp-token-length", 6L));
        assertThat(value("otp-token-length")).isEqualTo("6");
        verify(this.repository).flush();

        assertThat(update("{\"otp-delivery-email-subject\":\"Your code\",\"otp-token-length\":6}")).isEmpty();
    }

    @Test
    void aSettingThatDoesNotExistIsIgnored() {
        assertThat(update("{\"otp-delivery-sms-text\":\"Hi\",\"otp-token-live-time\":60}")).isEmpty();
    }

    @Test
    void allSettingsAreReadWithTheirTypes() {
        when(this.repository.findAll()).thenReturn(List.copyOf(this.stored.values()));

        assertThat(this.service.retrieveAll()).containsEntry("otp-token-length", 5).containsEntry("otp-delivery-email-enable", true)
                .containsEntry("otp-delivery-method", "email");
    }

    @Test
    void emailIsTheMethodWhenNoneIsStored() {
        this.stored.remove("otp-delivery-method");

        assertThat(this.service.getDeliveryMethod()).isEqualTo("email");
    }

    @Test
    void aLiveTimeBelowOneSecondFallsBackToTheDefault() {
        store("otp-token-live-time", "0");
        store("access-token-live-time", "-1");
        store("access-token-live-time-extended", null);
        store("otp-delivery-sms-provider", "0");

        assertThat(this.service.getOTPTokenLiveTime()).isEqualTo(300);
        assertThat(this.service.getAccessTokenLiveTime()).isEqualTo(86400);
        assertThat(this.service.getAccessTokenExtendedLiveTime()).isEqualTo(604800);
        assertThat(this.service.getSMSProviderId()).isNull();
        assertThat(this.service.getOTPTokenLength()).isEqualTo(5);
    }

    @Test
    void storedValuesAreUsedWhenValid() {
        store("otp-token-live-time", "60");
        store("access-token-live-time", "3600");
        store("access-token-live-time-extended", "7200");
        store("otp-delivery-sms-provider", "4");

        assertThat(this.service.getOTPTokenLiveTime()).isEqualTo(60);
        assertThat(this.service.getAccessTokenLiveTime()).isEqualTo(3600);
        assertThat(this.service.getAccessTokenExtendedLiveTime()).isEqualTo(7200);
        assertThat(this.service.getSMSProviderId()).isEqualTo(4);
    }

    @Test
    void theStoredMessageIsFilledIn() {
        store("otp-delivery-email-subject", "Code for {{firstname}}");
        store("otp-delivery-email-body", "{{username}}: {{token}}, {{tokenlivetime}}s");
        store("otp-delivery-sms-text", "{{token}}");

        assertThat(this.service.getFormattedEmailSubjectFor(user(), request())).isEqualTo("Code for Jane");
        assertThat(this.service.getFormattedEmailBodyFor(user(), request())).isEqualTo("jane: 48213, 300s");
        assertThat(this.service.getFormattedSmsTextFor(user(), request())).isEqualTo("48213");
    }

    /** The defaults used {token}, which is not filled in, so the user got a message without a code. */
    @Test
    void theDefaultMessagesContainTheCode() {
        assertThat(this.service.getFormattedEmailBodyFor(user(), request())).contains("jane").contains("48213");
        assertThat(this.service.getFormattedSmsTextFor(user(), request())).contains("48213");
    }

    private Map<String, Object> update(final String body) {
        return this.service.update(JsonCommand.from(body, this.json.parse(body), this.json, "TWOFACTOR_CONFIGURATION", null, null, null,
                null, null, null, null, null, null, null, null, null, null));
    }

    private void store(final String name, final String value) {
        this.stored.put(name, new TwoFactorConfiguration().setName(name).setValue(value));
    }

    private String value(final String name) {
        return this.stored.get(name).getValue();
    }

    private static AppUser user() {
        final AppUser user = mock(AppUser.class);
        when(user.getUsername()).thenReturn("jane");
        when(user.getFirstname()).thenReturn("Jane");
        return user;
    }

    private static OTPRequest request() {
        return OTPRequest.create("48213", 300, false, new OTPDeliveryMethod().setName("email").setTarget("jane@example.org"));
    }

    @Test
    void aMethodCanBeChosenBeforeAnySettingExists() {
        this.stored.clear();

        assertThat(update("{\"otp-delivery-method\":\"totp\"}")).isEqualTo(Map.of("otp-delivery-method", "totp"));
        assertThat(this.service.isTotpDeliveryEnabled()).isTrue();
    }

    @Test
    void choosingTheSameMethodAgainRepairsAFlagThatDisagrees() {
        store("otp-delivery-email-enable", null);

        assertThat(update("{\"otp-delivery-method\":\"email\"}")).isEqualTo(Map.of("otp-delivery-email-enable", true));
        assertThat(value("otp-delivery-email-enable")).isEqualTo("true");
    }

    @Test
    void theMessageMayNameTheStaffMembersPhone() {
        store("otp-delivery-sms-text", "{{token}} for [{{mobileno}}]");
        final AppUser user = user();
        final Staff staff = mock(Staff.class);
        assertThat(this.service.getFormattedSmsTextFor(user, request())).isEqualTo("48213 for []");

        when(user.getStaff()).thenReturn(staff);
        assertThat(this.service.getFormattedSmsTextFor(user, request())).isEqualTo("48213 for []");

        when(staff.getMobileNo()).thenReturn("0700000000");
        assertThat(this.service.getFormattedSmsTextFor(user, request())).isEqualTo("48213 for [0700000000]");
    }
}
