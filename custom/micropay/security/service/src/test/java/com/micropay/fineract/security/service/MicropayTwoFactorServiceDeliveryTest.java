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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.EmailDetail;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.PlatformEmailService;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.data.OTPDeliveryMethod;
import org.apache.fineract.infrastructure.security.data.OTPRequest;
import org.apache.fineract.infrastructure.security.domain.OTPRequestRepository;
import org.apache.fineract.infrastructure.security.domain.TFAccessToken;
import org.apache.fineract.infrastructure.security.domain.TFAccessTokenRepository;
import org.apache.fineract.infrastructure.security.exception.AccessTokenInvalidIException;
import org.apache.fineract.infrastructure.security.exception.OTPDeliveryMethodInvalidException;
import org.apache.fineract.infrastructure.security.exception.OTPTokenInvalidException;
import org.apache.fineract.infrastructure.security.exception.TotpEnrollmentRequiredException;
import org.apache.fineract.infrastructure.security.service.AccessTokenGenerationService;
import org.apache.fineract.infrastructure.security.service.TotpService;
import org.apache.fineract.infrastructure.security.service.TwoFactorConfigurationService;
import org.apache.fineract.infrastructure.sms.domain.SmsMessage;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageRepository;
import org.apache.fineract.infrastructure.sms.scheduler.SmsMessageScheduledJobService;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.apache.fineract.useradministration.exception.UserNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;

/** Which way a login code is sent, and when a session token is accepted. */
@ExtendWith(MockitoExtension.class)
class MicropayTwoFactorServiceDeliveryTest {

    private static final long USER_ID = 7L;

    @Mock
    private AccessTokenGenerationService accessTokenGenerationService;
    @Mock
    private PlatformEmailService emailService;
    @Mock
    private SmsMessageScheduledJobService smsJob;
    @Mock
    private OTPRequestRepository otpRequests;
    @Mock
    private TFAccessTokenRepository accessTokens;
    @Mock
    private SmsMessageRepository smsMessages;
    @Mock
    private TwoFactorConfigurationService settings;
    @Mock
    private TotpService totpService;
    @Mock
    private AppUserRepository users;
    @Mock
    private MicropayConfigurationService configuration;
    @Mock
    private CacheManager cacheManager;
    @Mock
    private MicropayOtpAttemptGuard attemptGuard;

    @InjectMocks
    private MicropayTwoFactorServiceImpl service;

    @Mock
    private AppUser user;
    @Mock
    private Staff staff;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(FineractPlatformTenant.builder().id(1L).tenantIdentifier("default").name("default").timezoneId("UTC").build());
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 15))));
        lenient().when(this.user.getId()).thenReturn(USER_ID);
        lenient().when(this.user.getEmail()).thenReturn("jane@example.org");
        lenient().when(this.user.getFirstname()).thenReturn("Jane");
        lenient().when(this.user.getLastname()).thenReturn("Tester");
        lenient().when(this.users.findById(USER_ID)).thenReturn(Optional.of(this.user));
        lenient().when(this.settings.getOTPTokenLength()).thenReturn(6);
        lenient().when(this.settings.getOTPTokenLiveTime()).thenReturn(300);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aCodeIsEmailedToTheUser() {
        useEmail();
        when(this.settings.getFormattedEmailSubjectFor(eq(this.user), any())).thenReturn("Code");
        when(this.settings.getFormattedEmailBodyFor(eq(this.user), any())).thenReturn("Your code");

        final OTPRequest request = this.service.createNewOTPToken(this.user, "EMAIL", true);

        assertThat(request.getToken()).hasSize(6);
        assertThat(request.getMetadata().isExtendedAccessToken()).isTrue();
        assertThat(request.getMetadata().getTokenLiveTimeInSec()).isEqualTo(300);
        final ArgumentCaptor<EmailDetail> email = ArgumentCaptor.forClass(EmailDetail.class);
        verify(this.emailService).sendDefinedEmail(email.capture());
        assertThat(email.getValue().getAddress()).isEqualTo("jane@example.org");
        assertThat(email.getValue().getBody()).isEqualTo("Your code");
        verify(this.otpRequests).addOTPRequest(this.user, request);
    }

    @Test
    void aCodeIsTextedToTheStaffMembersPhone() {
        useSms();
        when(this.settings.getFormattedSmsTextFor(eq(this.user), any())).thenReturn("Your code");

        final OTPRequest request = this.service.createNewOTPToken(this.user, "sms", false);

        final ArgumentCaptor<SmsMessage> sms = ArgumentCaptor.forClass(SmsMessage.class);
        verify(this.smsMessages).save(sms.capture());
        assertThat(sms.getValue().getMobileNo()).isEqualTo("0700000000");
        assertThat(sms.getValue().getMessage()).isEqualTo("Your code");
        verify(this.smsJob).sendTriggeredMessage(any(), eq(4L));
        verify(this.otpRequests).addOTPRequest(this.user, request);
        verifyNoInteractions(this.emailService);
    }

    @Test
    void noTextIsSentWithoutAPhoneNumberAProviderOrAStaffMember() {
        useSms();
        when(this.staff.getMobileNo()).thenReturn(" ");
        assertSmsIsNotPossible();

        when(this.user.getStaff()).thenReturn(null);
        assertSmsIsNotPossible();

        when(this.settings.getSMSProviderId()).thenReturn(null);
        assertSmsIsNotPossible();
        verifyNoInteractions(this.smsMessages, this.smsJob, this.otpRequests);
    }

    @Test
    void onlyTheConfiguredMethodCanBeAskedFor() {
        useEmail();

        assertThatThrownBy(() -> this.service.createNewOTPToken(this.user, "sms", false))
                .isInstanceOf(OTPDeliveryMethodInvalidException.class);
        verifyNoInteractions(this.otpRequests, this.smsMessages);
    }

    @Test
    void anAuthenticatorUserGetsNoCodeButMustHaveEnrolled() {
        when(this.settings.getDeliveryMethod()).thenReturn("totp");

        assertThat(this.service.getDeliveryMethodsForUser(this.user)).isEmpty();
        assertThatThrownBy(() -> this.service.createNewOTPToken(this.user, "totp", false))
                .isInstanceOf(TotpEnrollmentRequiredException.class);

        when(this.user.isTotpEnabled()).thenReturn(true);
        assertThat(this.service.getDeliveryMethodsForUser(this.user)).extracting(OTPDeliveryMethod::getName).containsExactly("totp");
        assertThat(this.service.createNewOTPToken(this.user, "totp", false).getToken()).isEmpty();
        verifyNoInteractions(this.emailService, this.smsMessages);
    }

    @Test
    void theUserIsShownWhereTheCodeGoes() {
        useEmail();
        assertThat(this.service.getDeliveryMethodsForUser(this.user)).extracting(OTPDeliveryMethod::getTarget)
                .containsExactly("jane@example.org");

        useSms();
        assertThat(this.service.getDeliveryMethodsForUser(this.user)).extracting(OTPDeliveryMethod::getTarget)
                .containsExactly("0700000000");
    }

    @Test
    void noCodeIsKeptWhenTheEmailFails() {
        useEmail();
        doThrow(new IllegalStateException("mail server down")).when(this.emailService).sendDefinedEmail(any());

        assertThatThrownBy(() -> this.service.createNewOTPToken(this.user, "email", false)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(this.otpRequests);
    }

    @Test
    void anUnknownExpiredOrDisabledSessionTokenIsRefused() {
        assertThatThrownBy(() -> this.service.validateTwoFactorAccessToken(this.user, "unknown"))
                .isInstanceOf(AccessTokenInvalidIException.class);

        when(this.accessTokens.findByUserAndToken(this.user, "expired")).thenReturn(TFAccessToken.create("expired", this.user, -10));
        assertThatThrownBy(() -> this.service.validateTwoFactorAccessToken(this.user, "expired"))
                .isInstanceOf(AccessTokenInvalidIException.class);

        final TFAccessToken disabled = TFAccessToken.create("disabled", this.user, 600);
        disabled.setEnabled(false);
        when(this.accessTokens.findByUserAndToken(this.user, "disabled")).thenReturn(disabled);
        assertThatThrownBy(() -> this.service.validateTwoFactorAccessToken(this.user, "disabled"))
                .isInstanceOf(AccessTokenInvalidIException.class);

        when(this.accessTokens.findByUserAndToken(this.user, "good")).thenReturn(TFAccessToken.create("good", this.user, 600));
        this.service.validateTwoFactorAccessToken(this.user, "good");
    }

    @Test
    void signingOutDisablesTheSessionTokenOnce() {
        final TFAccessToken token = TFAccessToken.create("good", this.user, 600);
        when(this.accessTokens.findByUserAndToken(this.user, "good")).thenReturn(token);

        assertThat(this.service.invalidateAccessToken(this.user, signOut())).isSameAs(token);
        assertThat(token.isEnabled()).isFalse();
        verify(this.accessTokens).save(token);

        assertThatThrownBy(() -> this.service.invalidateAccessToken(this.user, signOut())).isInstanceOf(AccessTokenInvalidIException.class);
    }

    private void assertSmsIsNotPossible() {
        assertThat(this.service.getDeliveryMethodsForUser(this.user)).isEmpty();
        assertThatThrownBy(() -> this.service.createNewOTPToken(this.user, "sms", false))
                .isInstanceOf(OTPDeliveryMethodInvalidException.class);
        verify(this.smsMessages, never()).save(any(SmsMessage.class));
    }

    private void useEmail() {
        when(this.settings.getDeliveryMethod()).thenReturn("email");
        lenient().when(this.settings.isEmailEnabled()).thenReturn(true);
    }

    private void useSms() {
        when(this.settings.getDeliveryMethod()).thenReturn("sms");
        lenient().when(this.settings.isSMSEnabled()).thenReturn(true);
        lenient().when(this.settings.getSMSProviderId()).thenReturn(4);
        lenient().when(this.user.getStaff()).thenReturn(this.staff);
        lenient().when(this.staff.getMobileNo()).thenReturn("0700000000");
    }

    private static JsonCommand signOut() {
        final FromJsonHelper helper = new FromJsonHelper();
        final String body = "{\"token\":\"good\"}";
        return JsonCommand.from(body, helper.parse(body), helper, "TWOFACTOR_ACCESSTOKEN", null, null, null, null, null, null, null, null,
                null, null, null, null, null);
    }

    @Test
    void noCodeIsSentWhenTheMethodIsSwitchedOffOrUnknown() {
        useEmail();
        when(this.settings.isEmailEnabled()).thenReturn(false);
        assertMethodIsRefused("email");

        useSms();
        when(this.settings.isSMSEnabled()).thenReturn(false);
        assertMethodIsRefused("sms");

        when(this.settings.getDeliveryMethod()).thenReturn("pigeon");
        assertMethodIsRefused("pigeon");
        verifyNoInteractions(this.emailService, this.smsMessages, this.otpRequests);
    }

    private void assertMethodIsRefused(final String method) {
        assertThat(this.service.getDeliveryMethodsForUser(this.user)).isEmpty();
        assertThatThrownBy(() -> this.service.createNewOTPToken(this.user, method, false))
                .isInstanceOf(OTPDeliveryMethodInvalidException.class);
    }

    @Test
    void anAuthenticatorCodeNeedsAKnownUserWhoHasEnrolled() {
        when(this.settings.isTotpDeliveryEnabled()).thenReturn(true);
        lenient().when(this.settings.getDeliveryMethod()).thenReturn("totp");
        assertThatThrownBy(() -> this.service.createAccessTokenFromOTP(this.user, "123456"))
                .isInstanceOf(TotpEnrollmentRequiredException.class);

        when(this.users.findById(USER_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> this.service.createAccessTokenFromOTP(this.user, "123456")).isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> this.service.createNewOTPToken(this.user, "totp", false)).isInstanceOf(UserNotFoundException.class);
        verifyNoInteractions(this.totpService, this.accessTokens);
    }

    @Test
    void anAuthenticatorSessionIsLongOnlyWhenThatWasAskedFor() {
        when(this.settings.isTotpDeliveryEnabled()).thenReturn(true);
        when(this.user.isTotpEnabled()).thenReturn(true);
        when(this.totpService.verifyForUser(this.user, "123456")).thenReturn(true);
        when(this.attemptGuard.claimTotpCode(this.user, "123456")).thenReturn(true);
        lenient().when(this.settings.getAccessTokenLiveTime()).thenReturn(60);
        lenient().when(this.settings.getAccessTokenExtendedLiveTime()).thenReturn(86400);
        when(this.accessTokenGenerationService.generateRandomToken()).thenReturn("token");
        lenient().when(this.configuration.retrieveMaxActiveSessions()).thenReturn(null);
        final OTPDeliveryMethod app = new OTPDeliveryMethod().setName("totp");
        when(this.otpRequests.getOTPRequestForUser(this.user)).thenReturn(null, OTPRequest.create("", 30, false, app),
                OTPRequest.create("", 30, true, app));

        assertThat(lifeInSeconds()).isEqualTo(60);
        assertThat(lifeInSeconds()).isEqualTo(60);
        assertThat(lifeInSeconds()).isEqualTo(86400);
    }

    private long lifeInSeconds() {
        final TFAccessToken token = this.service.createAccessTokenFromOTP(this.user, "123456");
        return java.time.Duration.between(token.getValidFrom(), token.getValidTo()).toSeconds();
    }

    @Test
    void aTextedOrEmailedCodeMustHaveBeenAskedForAndStillBeValid() {
        when(this.otpRequests.getOTPRequestForUser(this.user)).thenReturn(null,
                OTPRequest.create("48213", -10, false, new OTPDeliveryMethod().setName("email")));

        assertThatThrownBy(() -> this.service.createAccessTokenFromOTP(this.user, "48213")).isInstanceOf(OTPTokenInvalidException.class);
        assertThatThrownBy(() -> this.service.createAccessTokenFromOTP(this.user, "48213")).isInstanceOf(OTPTokenInvalidException.class);
        verifyNoInteractions(this.accessTokens);
        verify(this.attemptGuard, never()).recordFailure(any());
    }

    @Test
    void signingOutWithAnUnknownTokenIsRefused() {
        assertThatThrownBy(() -> this.service.invalidateAccessToken(this.user, signOut())).isInstanceOf(AccessTokenInvalidIException.class);
        verify(this.accessTokens, never()).save(any());
    }
}
