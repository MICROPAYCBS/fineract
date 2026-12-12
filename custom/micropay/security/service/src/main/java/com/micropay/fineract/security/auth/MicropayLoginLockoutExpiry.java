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

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

/**
 * Lifts a login lockout ({@code max-login-retry-attempts}) once it has lasted
 * {@code micropay.security.login-lockout-duration} (default 15 minutes; {@code 0} keeps unlocking to administrators).
 *
 * <p>
 * Upstream locks the user but keeps no lock time, so this records the time of each wrong password for users under the
 * retry limit in {@code m_micropay_appuser_login_failure}. Attempts against a locked user fail before the password is
 * checked and are not recorded, so the last recorded time is the attempt that locked the user: the lock lasts a fixed
 * time from then, however often someone keeps trying. Unlocking resets the failure count, giving a fresh set of tries.
 *
 * <p>
 * Nothing here may break a sign-in: a database error is logged and leaves the user as they were.
 */
@Component
public class MicropayLoginLockoutExpiry {

    private static final Logger LOG = LoggerFactory.getLogger(MicropayLoginLockoutExpiry.class);

    static final String SELECT_SQL = "SELECT last_failed_ms FROM m_micropay_appuser_login_failure WHERE appuser_id = ?";
    static final String UPDATE_SQL = "UPDATE m_micropay_appuser_login_failure SET last_failed_ms = ? WHERE appuser_id = ?";
    static final String INSERT_SQL = "INSERT INTO m_micropay_appuser_login_failure (appuser_id, last_failed_ms) VALUES (?, ?)";
    static final String DELETE_SQL = "DELETE FROM m_micropay_appuser_login_failure WHERE appuser_id = ?";

    private static final String USERS_CACHE = "users";
    private static final String USERS_BY_USERNAME_CACHE = "usersByUsername";

    private final AppUserRepository appUserRepository;
    private final ConfigurationDomainService configurationDomainService;
    private final JdbcTemplate jdbcTemplate;
    private final CacheManager cacheManager;
    private final TransactionTemplate transactionTemplate;
    private final Duration lockDuration;
    private final Clock clock;

    @Autowired
    public MicropayLoginLockoutExpiry(final AppUserRepository appUserRepository,
            final ConfigurationDomainService configurationDomainService, final JdbcTemplate jdbcTemplate, final CacheManager cacheManager,
            final PlatformTransactionManager transactionManager,
            @Value("${micropay.security.login-lockout-duration:15m}") final Duration lockDuration) {
        this(appUserRepository, configurationDomainService, jdbcTemplate, cacheManager, transactionManager, lockDuration,
                Clock.systemUTC());
    }

    MicropayLoginLockoutExpiry(final AppUserRepository appUserRepository, final ConfigurationDomainService configurationDomainService,
            final JdbcTemplate jdbcTemplate, final CacheManager cacheManager, final PlatformTransactionManager transactionManager,
            final Duration lockDuration, final Clock clock) {
        this.appUserRepository = appUserRepository;
        this.configurationDomainService = configurationDomainService;
        this.jdbcTemplate = jdbcTemplate;
        this.cacheManager = cacheManager;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.lockDuration = lockDuration;
        this.clock = clock;
    }

    /**
     * Records when a user under the retry limit gave a wrong password (or other non-lock failure). Called on the
     * request thread by {@link MicropayAuthenticationEventsPostProcessor}, not as an application event listener: those
     * run without a tenant.
     */
    public void onAuthenticationFailure(final AbstractAuthenticationFailureEvent event) {
        if (!enabled() || event.getException() instanceof LockedException) {
            return;
        }
        final String username = usernameOf(event.getAuthentication());
        if (username == null) {
            return;
        }
        try {
            if (!configurationDomainService.isMaxLoginRetriesEnabled()) {
                return;
            }
            final AppUser user = appUserRepository.findAppUserByName(username);
            if (user == null || !user.isLoginRetryLimitEnabled()) {
                return;
            }
            recordFailure(user.getId(), clock.millis());
        } catch (final RuntimeException ex) {
            LOG.warn("Could not record the failed sign-in time; a lockout from it will need an administrator to lift", ex);
        }
    }

    /**
     * Called when an attempt fails because the user is locked.
     *
     * @return {@code true} if the lock had expired and was lifted, so the attempt can be tried again
     */
    public boolean unlockIfExpired(final Authentication attempt) {
        if (!enabled()) {
            return false;
        }
        final String username = usernameOf(attempt);
        if (username == null) {
            return false;
        }
        try {
            final boolean unlocked = Boolean.TRUE.equals(transactionTemplate.execute(status -> unlockInTransaction(username)));
            if (unlocked) {
                evictUserCaches();
            }
            return unlocked;
        } catch (final RuntimeException ex) {
            LOG.warn("Could not check whether a login lockout has expired; the user stays locked", ex);
            return false;
        }
    }

    private boolean unlockInTransaction(final String username) {
        final AppUser user = appUserRepository.findAppUserByName(username);
        if (user == null || user.isAccountNonLocked() || !user.isLoginRetryLimitEnabled()) {
            return false;
        }
        final long now = clock.millis();
        final List<Long> lastFailed = jdbcTemplate.queryForList(SELECT_SQL, Long.class, user.getId());
        if (lastFailed.isEmpty() || lastFailed.get(0) == null) {
            // locked with no recorded time (before this was deployed, or the record failed): start the clock now
            recordFailure(user.getId(), now);
            return false;
        }
        if (now - lastFailed.get(0) < lockDuration.toMillis()) {
            return false;
        }
        // upstream's own unlock: turning the retry limit off resets the count and unlocks; then turn it back on
        user.updateLoginRetryLimitEnabled(false);
        user.updateLoginRetryLimitEnabled(true);
        appUserRepository.saveAndFlush(user);
        jdbcTemplate.update(DELETE_SQL, user.getId());
        LOG.info("Login lockout expired for user id {}; unlocked", user.getId());
        return true;
    }

    private void recordFailure(final Long appUserId, final long atMillis) {
        if (jdbcTemplate.update(UPDATE_SQL, atMillis, appUserId) > 0) {
            return;
        }
        try {
            jdbcTemplate.update(INSERT_SQL, appUserId, atMillis);
        } catch (final DuplicateKeyException concurrentInsert) {
            jdbcTemplate.update(UPDATE_SQL, atMillis, appUserId);
        }
    }

    private boolean enabled() {
        return lockDuration != null && !lockDuration.isNegative() && !lockDuration.isZero();
    }

    private static String usernameOf(final Authentication authentication) {
        return authentication != null && StringUtils.hasText(authentication.getName()) ? authentication.getName() : null;
    }

    private void evictUserCaches() {
        for (final String name : List.of(USERS_CACHE, USERS_BY_USERNAME_CACHE)) {
            final Cache cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
    }
}
