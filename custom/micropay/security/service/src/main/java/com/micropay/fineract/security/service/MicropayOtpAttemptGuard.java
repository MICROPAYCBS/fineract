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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Limits two-factor code guessing and stops an authenticator code from being used twice.
 *
 * <p>
 * After {@link #MAX_FAILED_ATTEMPTS} wrong codes the user's two-factor step is locked for {@link #LOCK_DURATION}; the
 * caller also discards the pending emailed or texted code, so the user has to sign in again for a new one. A correct
 * code clears the count. An accepted authenticator code is remembered for {@link #REPLAY_WINDOW}, which covers the
 * verifier's ±1 time-step window, so an intercepted code cannot be replayed.
 *
 * <p>
 * State is held in memory, per tenant and user, like the pending one-time codes in {@code OTPRequestRepository}. With
 * more than one Fineract node each node counts on its own; move this to a shared store before scaling out.
 */
@Component
@ConditionalOnProperty("fineract.security.2fa.enabled")
public class MicropayOtpAttemptGuard {

    static final int MAX_FAILED_ATTEMPTS = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    static final Duration REPLAY_WINDOW = Duration.ofSeconds(90);

    private final Clock clock;
    private final ConcurrentHashMap<String, Failures> failures = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, UsedCode> usedCodes = new ConcurrentHashMap<>();

    public MicropayOtpAttemptGuard() {
        this(Clock.systemUTC());
    }

    MicropayOtpAttemptGuard(final Clock clock) {
        this.clock = clock;
    }

    /** Throws when the user has run out of attempts and the lock has not yet expired. */
    public void assertNotLocked(final AppUser user) {
        final String key = key(user);
        final Instant now = clock.instant();
        final Failures current = failures.computeIfPresent(key, (k, f) -> f.lockedUntil != null && !now.isBefore(f.lockedUntil) ? null : f);
        if (current != null && current.lockedUntil != null) {
            throw new OTPAttemptsExceededException(LOCK_DURATION.toMinutes());
        }
    }

    /**
     * Records a wrong code.
     *
     * @return true when this failure used up the last attempt and the user is now locked
     */
    public boolean recordFailure(final AppUser user) {
        final Instant now = clock.instant();
        final Failures updated = failures.compute(key(user), (k, f) -> {
            final int count = (f == null ? 0 : f.count) + 1;
            return new Failures(count, count >= MAX_FAILED_ATTEMPTS ? now.plus(LOCK_DURATION) : null);
        });
        return updated.lockedUntil != null;
    }

    public void recordSuccess(final AppUser user) {
        failures.remove(key(user));
    }

    /**
     * Marks an authenticator code as used.
     *
     * @return false when the same code was already accepted for this user within the replay window
     */
    public boolean claimTotpCode(final AppUser user, final String code) {
        final Instant now = clock.instant();
        final String normalized = code == null ? "" : code.trim();
        final boolean[] claimed = { false };
        usedCodes.compute(key(user), (k, used) -> {
            if (used != null && now.isBefore(used.usedAt.plus(REPLAY_WINDOW)) && codesEqual(used.code, normalized)) {
                return used;
            }
            claimed[0] = true;
            return new UsedCode(normalized, now);
        });
        return claimed[0];
    }

    /** Constant-time comparison, so response timing does not reveal how much of a code was right. */
    public static boolean codesEqual(final String expected, final String provided) {
        if (expected == null || provided == null) {
            return false;
        }
        return MessageDigest.isEqual(expected.trim().toUpperCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8),
                provided.trim().toUpperCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
    }

    private static String key(final AppUser user) {
        return ThreadLocalContextUtil.getTenant().getTenantIdentifier() + ":" + user.getId();
    }

    private record Failures(int count, Instant lockedUntil) {
    }

    private record UsedCode(String code, Instant usedAt) {
    }
}
