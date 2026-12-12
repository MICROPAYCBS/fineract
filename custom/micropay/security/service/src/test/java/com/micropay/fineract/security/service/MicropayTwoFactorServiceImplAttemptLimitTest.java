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

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.PlatformEmailService;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.constants.TwoFactorConstants;
import org.apache.fineract.infrastructure.security.data.OTPDeliveryMethod;
import org.apache.fineract.infrastructure.security.data.OTPRequest;
import org.apache.fineract.infrastructure.security.domain.OTPRequestRepository;
import org.apache.fineract.infrastructure.security.domain.TFAccessToken;
import org.apache.fineract.infrastructure.security.domain.TFAccessTokenRepository;
import org.apache.fineract.infrastructure.security.exception.OTPTokenInvalidException;
import org.apache.fineract.infrastructure.security.service.AccessTokenGenerationService;
import org.apache.fineract.infrastructure.security.service.TotpService;
import org.apache.fineract.infrastructure.security.service.TwoFactorConfigurationService;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageRepository;
import org.apache.fineract.infrastructure.sms.scheduler.SmsMessageScheduledJobService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.cache.CacheManager;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MicropayTwoFactorServiceImplAttemptLimitTest {

    private static final String OTP = "48213";

    @Mock
    private AccessTokenGenerationService accessTokenGenerationService;
    @Mock
    private PlatformEmailService emailService;
    @Mock
    private SmsMessageScheduledJobService smsMessageScheduledJobService;
    @Mock
    private OTPRequestRepository otpRequestRepository;
    @Mock
    private TFAccessTokenRepository tfAccessTokenRepository;
    @Mock
    private SmsMessageRepository smsMessageRepository;
    @Mock
    private TwoFactorConfigurationService configurationService;
    @Mock
    private TotpService totpService;
    @Mock
    private AppUserRepository appUserRepository;
    @Mock
    private MicropayConfigurationService configurationDomainService;
    @Mock
    private CacheManager cacheManager;
    @Mock
    private AppUser user;

    private MicropayTwoFactorServiceImpl twoFactorService;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(FineractPlatformTenant.builder().id(1L).tenantIdentifier("default").name("default").timezoneId("UTC").build());
        twoFactorService = new MicropayTwoFactorServiceImpl(accessTokenGenerationService, emailService, smsMessageScheduledJobService,
                otpRequestRepository, tfAccessTokenRepository, smsMessageRepository, configurationService, totpService, appUserRepository,
                configurationDomainService, cacheManager, new MicropayOtpAttemptGuard());

        when(user.getId()).thenReturn(7L);
        when(user.getUsername()).thenReturn("teller");
        when(appUserRepository.findById(7L)).thenReturn(Optional.of(user));
        when(configurationService.getAccessTokenLiveTime()).thenReturn(3600);
        when(configurationDomainService.retrieveMaxActiveSessions()).thenReturn(null);
        when(accessTokenGenerationService.generateRandomToken()).thenReturn("SESSIONTOKEN");
        when(tfAccessTokenRepository.save(any(TFAccessToken.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private void useEmailCode() {
        when(configurationService.isTotpDeliveryEnabled()).thenReturn(false);
        when(otpRequestRepository.getOTPRequestForUser(user)).thenReturn(
                OTPRequest.create(OTP, 300, false, new OTPDeliveryMethod().setName(TwoFactorConstants.EMAIL_DELIVERY_METHOD_NAME)));
    }

    private void useAuthenticatorApp() {
        when(configurationService.isTotpDeliveryEnabled()).thenReturn(true);
        when(configurationService.getDeliveryMethod()).thenReturn(TwoFactorConstants.TOTP_DELIVERY_METHOD_NAME);
        when(user.isTotpEnabled()).thenReturn(true);
        when(totpService.verifyForUser(user, "123456")).thenReturn(true);
    }

    @Test
    void wrongCodesBurnThePendingCodeOnTheLastAttempt() {
        useEmailCode();
        for (int i = 1; i < MicropayOtpAttemptGuard.MAX_FAILED_ATTEMPTS; i++) {
            assertThrows(OTPTokenInvalidException.class, () -> twoFactorService.createAccessTokenFromOTP(user, "00000", null, null));
        }
        verify(otpRequestRepository, never()).deleteOTPRequestForUser(user);

        assertThrows(OTPAttemptsExceededException.class, () -> twoFactorService.createAccessTokenFromOTP(user, "00000", null, null));
        verify(otpRequestRepository).deleteOTPRequestForUser(user);

        // even the right code is refused while locked
        assertThrows(OTPAttemptsExceededException.class, () -> twoFactorService.createAccessTokenFromOTP(user, OTP, null, null));
        verify(tfAccessTokenRepository, never()).save(any());
    }

    @Test
    void noNewCodeIsSentWhileLocked() {
        useEmailCode();
        for (int i = 0; i < MicropayOtpAttemptGuard.MAX_FAILED_ATTEMPTS; i++) {
            assertThrows(RuntimeException.class, () -> twoFactorService.createAccessTokenFromOTP(user, "00000", null, null));
        }

        assertThrows(OTPAttemptsExceededException.class,
                () -> twoFactorService.createNewOTPToken(user, TwoFactorConstants.EMAIL_DELIVERY_METHOD_NAME, false));
        verify(emailService, never()).sendDefinedEmail(any());
    }

    @Test
    void theRightCodeAfterSomeMistakesSignsIn() {
        useEmailCode();
        assertThrows(OTPTokenInvalidException.class, () -> twoFactorService.createAccessTokenFromOTP(user, "00000", null, null));

        assertNotNull(twoFactorService.createAccessTokenFromOTP(user, OTP, null, null));
        verify(otpRequestRepository, times(1)).deleteOTPRequestForUser(user);
    }

    @Test
    void anAuthenticatorCodeCannotBeReplayed() {
        useAuthenticatorApp();
        assertNotNull(twoFactorService.createAccessTokenFromOTP(user, "123456", null, null));

        assertThrows(OTPTokenInvalidException.class, () -> twoFactorService.createAccessTokenFromOTP(user, "123456", null, null));
        verify(tfAccessTokenRepository, times(1)).save(any());
    }

    @Test
    void wrongAuthenticatorCodesLockTheUser() {
        useAuthenticatorApp();
        when(totpService.verifyForUser(any(), anyString())).thenReturn(false);
        for (int i = 1; i < MicropayOtpAttemptGuard.MAX_FAILED_ATTEMPTS; i++) {
            assertThrows(OTPTokenInvalidException.class, () -> twoFactorService.createAccessTokenFromOTP(user, "111111", null, null));
        }
        assertThrows(OTPAttemptsExceededException.class, () -> twoFactorService.createAccessTokenFromOTP(user, "111111", null, null));
    }
}
