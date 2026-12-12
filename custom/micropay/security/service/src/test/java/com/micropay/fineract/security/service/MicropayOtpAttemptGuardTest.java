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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MicropayOtpAttemptGuardTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T08:00:00Z"));
    private final MicropayOtpAttemptGuard guard = new MicropayOtpAttemptGuard(clock);
    private final AppUser user = userWithId(7L);

    @BeforeEach
    void setUp() {
        setTenant("default");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void locksAfterMaxFailuresAndUnlocksAfterTheLockDuration() {
        for (int i = 1; i < MicropayOtpAttemptGuard.MAX_FAILED_ATTEMPTS; i++) {
            assertFalse(guard.recordFailure(user));
            assertDoesNotThrow(() -> guard.assertNotLocked(user));
        }
        assertTrue(guard.recordFailure(user));
        assertThrows(OTPAttemptsExceededException.class, () -> guard.assertNotLocked(user));

        clock.advance(MicropayOtpAttemptGuard.LOCK_DURATION.minusSeconds(1));
        assertThrows(OTPAttemptsExceededException.class, () -> guard.assertNotLocked(user));

        clock.advance(Duration.ofSeconds(1));
        assertDoesNotThrow(() -> guard.assertNotLocked(user));
        // the count starts again after the lock expires
        assertFalse(guard.recordFailure(user));
    }

    @Test
    void successClearsTheCount() {
        for (int i = 1; i < MicropayOtpAttemptGuard.MAX_FAILED_ATTEMPTS; i++) {
            guard.recordFailure(user);
        }
        guard.recordSuccess(user);
        assertFalse(guard.recordFailure(user));
    }

    @Test
    void countsPerTenantAndUser() {
        for (int i = 0; i < MicropayOtpAttemptGuard.MAX_FAILED_ATTEMPTS; i++) {
            guard.recordFailure(user);
        }
        assertDoesNotThrow(() -> guard.assertNotLocked(userWithId(8L)));
        setTenant("other");
        assertDoesNotThrow(() -> guard.assertNotLocked(user));
    }

    @Test
    void anAuthenticatorCodeCanBeUsedOnlyOnceWithinTheWindow() {
        assertTrue(guard.claimTotpCode(user, "123456"));
        assertFalse(guard.claimTotpCode(user, " 123456 "));
        assertTrue(guard.claimTotpCode(user, "654321"));

        clock.advance(MicropayOtpAttemptGuard.REPLAY_WINDOW);
        assertTrue(guard.claimTotpCode(user, "654321"));
    }

    @Test
    void codesEqualIgnoresCaseAndSurroundingSpaceOnly() {
        assertTrue(MicropayOtpAttemptGuard.codesEqual("ab12C", " AB12c "));
        assertFalse(MicropayOtpAttemptGuard.codesEqual("12345", "12346"));
        assertFalse(MicropayOtpAttemptGuard.codesEqual("12345", "1234"));
        assertFalse(MicropayOtpAttemptGuard.codesEqual("12345", null));
    }

    private static AppUser userWithId(final long id) {
        final AppUser appUser = mock(AppUser.class);
        when(appUser.getId()).thenReturn(id);
        return appUser;
    }

    private static void setTenant(final String identifier) {
        ThreadLocalContextUtil
                .setTenant(FineractPlatformTenant.builder().id(1L).tenantIdentifier(identifier).name(identifier).timezoneId("UTC").build());
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(final Instant start) {
            this.now = start;
        }

        void advance(final Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(final ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
