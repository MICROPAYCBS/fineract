/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.security.auth;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationFailureLockedEvent;
import org.springframework.transaction.PlatformTransactionManager;

class MicropayLoginLockoutExpiryTest {

    private static final long NOW = Instant.parse("2026-12-12T10:00:00Z").toEpochMilli();
    private static final Duration LOCK = Duration.ofMinutes(15);
    private static final UsernamePasswordAuthenticationToken ATTEMPT = new UsernamePasswordAuthenticationToken("teller", "x");

    private final AppUserRepository repository = mock(AppUserRepository.class);
    private final ConfigurationDomainService configuration = mock(ConfigurationDomainService.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CacheManager cacheManager = mock(CacheManager.class);
    private final Cache cache = mock(Cache.class);
    private final AppUser user = mock(AppUser.class);

    private MicropayLoginLockoutExpiry expiry(final Duration duration) {
        return new MicropayLoginLockoutExpiry(repository, configuration, jdbc, cacheManager, mock(PlatformTransactionManager.class),
                duration, Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC));
    }

    @BeforeEach
    void setUp() {
        when(repository.findAppUserByName("teller")).thenReturn(user);
        when(user.getId()).thenReturn(7L);
        when(user.isLoginRetryLimitEnabled()).thenReturn(true);
        when(configuration.isMaxLoginRetriesEnabled()).thenReturn(true);
        when(cacheManager.getCache(anyString())).thenReturn(cache);
    }

    private void lastFailedAt(final long millis) {
        when(jdbc.queryForList(MicropayLoginLockoutExpiry.SELECT_SQL, Long.class, 7L)).thenReturn(List.of(millis));
    }

    @Test
    void aWrongPasswordRecordsItsTime() {
        when(jdbc.update(MicropayLoginLockoutExpiry.UPDATE_SQL, NOW, 7L)).thenReturn(0);

        expiry(LOCK).onAuthenticationFailure(new AuthenticationFailureBadCredentialsEvent(ATTEMPT, new BadCredentialsException("bad")));

        verify(jdbc).update(MicropayLoginLockoutExpiry.INSERT_SQL, 7L, NOW);
    }

    @Test
    void attemptsAgainstALockedUserDoNotExtendTheLock() {
        expiry(LOCK).onAuthenticationFailure(new AuthenticationFailureLockedEvent(ATTEMPT, new LockedException("locked")));

        verifyNoInteractions(jdbc);
    }

    @Test
    void usersOutsideTheRetryLimitAreNotRecorded() {
        when(user.isLoginRetryLimitEnabled()).thenReturn(false);

        expiry(LOCK).onAuthenticationFailure(new AuthenticationFailureBadCredentialsEvent(ATTEMPT, new BadCredentialsException("bad")));

        verifyNoInteractions(jdbc);
    }

    @Test
    void anExpiredLockIsLiftedAndTheCountReset() {
        when(user.isAccountNonLocked()).thenReturn(false);
        lastFailedAt(NOW - LOCK.toMillis());

        assertTrue(expiry(LOCK).unlockIfExpired(ATTEMPT));

        verify(user).updateLoginRetryLimitEnabled(false);
        verify(user).updateLoginRetryLimitEnabled(true);
        verify(repository).saveAndFlush(user);
        verify(jdbc).update(MicropayLoginLockoutExpiry.DELETE_SQL, 7L);
        verify(cache, times(2)).clear();
    }

    @Test
    void aLockStillRunningStays() {
        when(user.isAccountNonLocked()).thenReturn(false);
        lastFailedAt(NOW - LOCK.toMillis() + 1);

        assertFalse(expiry(LOCK).unlockIfExpired(ATTEMPT));

        verify(repository, never()).saveAndFlush(any());
        verify(user, never()).updateLoginRetryLimitEnabled(false);
    }

    @Test
    void aLockWithNoRecordedTimeStartsTheClockNow() {
        when(user.isAccountNonLocked()).thenReturn(false);
        when(jdbc.queryForList(MicropayLoginLockoutExpiry.SELECT_SQL, Long.class, 7L)).thenReturn(List.of());

        assertFalse(expiry(LOCK).unlockIfExpired(ATTEMPT));

        verify(jdbc).update(MicropayLoginLockoutExpiry.UPDATE_SQL, NOW, 7L);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void zeroDurationLeavesUnlockingToAnAdministrator() {
        when(user.isAccountNonLocked()).thenReturn(false);
        lastFailedAt(0L);

        assertFalse(expiry(Duration.ZERO).unlockIfExpired(ATTEMPT));
        expiry(Duration.ZERO).onAuthenticationFailure(new AuthenticationFailureBadCredentialsEvent(ATTEMPT, new BadCredentialsException("x")));

        verifyNoInteractions(repository);
    }

    @Test
    void aDatabaseErrorLeavesTheUserLockedWithoutFailingTheSignIn() {
        when(user.isAccountNonLocked()).thenReturn(false);
        when(jdbc.queryForList(eq(MicropayLoginLockoutExpiry.SELECT_SQL), eq(Long.class), any()))
                .thenThrow(new DataAccessResourceFailureException("down"));

        assertFalse(expiry(LOCK).unlockIfExpired(ATTEMPT));
    }

    private static AuthenticationFailureBadCredentialsEvent wrongPassword(final String username) {
        return new AuthenticationFailureBadCredentialsEvent(new UsernamePasswordAuthenticationToken(username, "x"),
                new BadCredentialsException("bad"));
    }

    @Test
    void aLaterWrongPasswordMovesTheRecordedTime() {
        when(jdbc.update(MicropayLoginLockoutExpiry.UPDATE_SQL, NOW, 7L)).thenReturn(1);

        expiry(LOCK).onAuthenticationFailure(wrongPassword("teller"));

        verify(jdbc, never()).update(eq(MicropayLoginLockoutExpiry.INSERT_SQL), any(), any());
    }

    @Test
    void twoWrongPasswordsAtTheSameMomentAreBothRecorded() {
        when(jdbc.update(MicropayLoginLockoutExpiry.INSERT_SQL, 7L, NOW)).thenThrow(new DuplicateKeyException("other request was first"));

        expiry(LOCK).onAuthenticationFailure(wrongPassword("teller"));

        verify(jdbc, times(2)).update(MicropayLoginLockoutExpiry.UPDATE_SQL, NOW, 7L);
    }

    @Test
    void nothingIsRecordedForAnUnknownUserANamelessAttemptOrWithTheLimitOff() {
        expiry(LOCK).onAuthenticationFailure(wrongPassword("nobody"));
        expiry(LOCK).onAuthenticationFailure(wrongPassword(" "));
        when(configuration.isMaxLoginRetriesEnabled()).thenReturn(false);
        expiry(LOCK).onAuthenticationFailure(wrongPassword("teller"));

        verifyNoInteractions(jdbc);
    }

    @Test
    void aFailureToRecordDoesNotFailTheSignIn() {
        when(configuration.isMaxLoginRetriesEnabled()).thenThrow(new DataAccessResourceFailureException("down"));

        assertDoesNotThrow(() -> expiry(LOCK).onAuthenticationFailure(wrongPassword("teller")));
    }

    @Test
    void onlyAKnownLockedUserUnderTheRetryLimitIsUnlocked() {
        lastFailedAt(0L);
        assertFalse(expiry(LOCK).unlockIfExpired(null));
        assertFalse(expiry(LOCK).unlockIfExpired(new UsernamePasswordAuthenticationToken("nobody", "x")));
        assertFalse(expiry(null).unlockIfExpired(ATTEMPT));
        assertFalse(expiry(LOCK.negated()).unlockIfExpired(ATTEMPT));

        when(user.isAccountNonLocked()).thenReturn(true);
        assertFalse(expiry(LOCK).unlockIfExpired(ATTEMPT));

        when(user.isAccountNonLocked()).thenReturn(false);
        when(user.isLoginRetryLimitEnabled()).thenReturn(false);
        assertFalse(expiry(LOCK).unlockIfExpired(ATTEMPT), "locked by an administrator, not by wrong passwords");

        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void anUnlockWorksWithTheSystemClockAndWithoutCaches() {
        when(cacheManager.getCache(anyString())).thenReturn(null);
        lastFailedAt(0L);

        assertTrue(new MicropayLoginLockoutExpiry(repository, configuration, jdbc, cacheManager, mock(PlatformTransactionManager.class), LOCK)
                .unlockIfExpired(ATTEMPT));

        verify(repository).saveAndFlush(user);
    }
}
