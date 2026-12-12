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

import java.util.function.Predicate;
import org.aopalliance.intercept.MethodInterceptor;
import org.apache.fineract.infrastructure.security.service.LoginAttemptEventListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.DefaultAuthenticationEventPublisher;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;

/**
 * Makes every sign-in attempt reach {@code LoginAttemptEventListener}, so it can count failures and lock the user
 * (global configuration {@code max-login-retry-attempts}), and {@link MicropayLoginLockoutExpiry}, which records when.
 *
 * <p>
 * Upstream builds its {@code ProviderManager} without an event publisher, and {@code POST /authentication} calls the
 * {@code customAuthenticationProvider} bean directly, so no event was ever published and the lockout never fired. Both
 * paths, the sign-in endpoint and HTTP Basic on every API call, go through that one provider bean. Wrapping it here
 * produces exactly one event per attempt without changing upstream files.
 *
 * <p>
 * The events go straight to those two listeners on the request thread, not through the application context: Fineract's
 * {@code applicationEventMulticaster} runs listeners on its {@code FineractEvent-} thread pool, which has no tenant, so
 * every listener's database lookup failed there. Delivering them here also means a lock is in place before the response
 * goes back.
 *
 * <p>
 * When an attempt fails because the user is locked, {@link MicropayLoginLockoutExpiry} may lift a lock that has
 * expired; the attempt is then tried once more against the unlocked user. Normal sign-ins pay nothing for this.
 */
@Component
public class MicropayAuthenticationEventsPostProcessor implements BeanPostProcessor {

    private static final Logger LOG = LoggerFactory.getLogger(MicropayAuthenticationEventsPostProcessor.class);

    static final String PROVIDER_BEAN_NAME = "customAuthenticationProvider";

    // resolved per attempt: a bean post-processor must not pull repositories in at startup
    private final ObjectProvider<LoginAttemptEventListener> loginAttempts;
    private final ObjectProvider<MicropayLoginLockoutExpiry> lockoutExpiry;

    public MicropayAuthenticationEventsPostProcessor(final ObjectProvider<LoginAttemptEventListener> loginAttempts,
            final ObjectProvider<MicropayLoginLockoutExpiry> lockoutExpiry) {
        this.loginAttempts = loginAttempts;
        this.lockoutExpiry = lockoutExpiry;
    }

    @Override
    public Object postProcessAfterInitialization(final Object bean, final String beanName) {
        if (!PROVIDER_BEAN_NAME.equals(beanName) || !(bean instanceof AuthenticationProvider)) {
            return bean;
        }
        final Predicate<Authentication> unlockIfExpired = attempt -> {
            final MicropayLoginLockoutExpiry expiry = lockoutExpiry.getIfAvailable();
            return expiry != null && expiry.unlockIfExpired(attempt);
        };
        return publishingProxy((AuthenticationProvider) bean, new DefaultAuthenticationEventPublisher(this::deliver), unlockIfExpired);
    }

    /**
     * An {@link ApplicationEventPublisher} that calls the sign-in listeners on the current thread. A listener error is
     * logged and never changes the outcome of the sign-in.
     */
    void deliver(final Object event) {
        try {
            final LoginAttemptEventListener counter = loginAttempts.getIfAvailable();
            if (event instanceof AbstractAuthenticationFailureEvent failure) {
                if (counter != null) {
                    counter.onAuthenticationFailure(failure);
                }
                final MicropayLoginLockoutExpiry expiry = lockoutExpiry.getIfAvailable();
                if (expiry != null) {
                    expiry.onAuthenticationFailure(failure);
                }
            } else if (event instanceof AuthenticationSuccessEvent success && counter != null) {
                counter.onAuthenticationSuccess(success);
            }
        } catch (final RuntimeException ex) {
            LOG.warn("Could not count a sign-in attempt toward the login lockout", ex);
        }
    }

    static Object publishingProxy(final AuthenticationProvider provider, final AuthenticationEventPublisher publisher) {
        return publishingProxy(provider, publisher, attempt -> false);
    }

    /**
     * A subclass proxy, so callers that inject the concrete provider type still get it.
     *
     * @param unlockIfExpired
     *            asked when an attempt fails with {@link LockedException}; {@code true} means the lock was lifted and
     *            the attempt is tried once more
     */
    static Object publishingProxy(final AuthenticationProvider provider, final AuthenticationEventPublisher publisher,
            final Predicate<Authentication> unlockIfExpired) {
        final ProxyFactory proxyFactory = new ProxyFactory(provider);
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAdvice((MethodInterceptor) invocation -> {
            if (!"authenticate".equals(invocation.getMethod().getName()) || invocation.getArguments().length != 1
                    || !(invocation.getArguments()[0] instanceof Authentication attempt)) {
                return invocation.proceed();
            }
            Object result;
            try {
                try {
                    result = invocation.proceed();
                } catch (final LockedException locked) {
                    if (!unlockIfExpired.test(attempt)) {
                        throw locked;
                    }
                    result = provider.authenticate(attempt);
                }
            } catch (final AuthenticationException ex) {
                publisher.publishAuthenticationFailure(ex, attempt);
                throw ex;
            }
            if (result instanceof Authentication authenticated) {
                publisher.publishAuthenticationSuccess(authenticated);
            }
            return result;
        });
        return proxyFactory.getProxy(provider.getClass().getClassLoader());
    }
}
