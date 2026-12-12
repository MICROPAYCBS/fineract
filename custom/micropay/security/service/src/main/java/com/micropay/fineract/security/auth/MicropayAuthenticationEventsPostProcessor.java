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
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ApplicationEventPublisherAware;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.DefaultAuthenticationEventPublisher;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;

/**
 * Makes sign-in attempts publish Spring Security authentication events, so {@code LoginAttemptEventListener} can count
 * failures and lock the user (global configuration {@code max-login-retry-attempts}).
 *
 * <p>
 * Upstream builds its {@code ProviderManager} without an event publisher, and {@code POST /authentication} calls the
 * {@code customAuthenticationProvider} bean directly, so no event was ever published and the lockout never fired. Both
 * paths, the sign-in endpoint and HTTP Basic on every API call, go through that one provider bean. Wrapping it here
 * publishes exactly one event per attempt without changing upstream files.
 *
 * <p>
 * When an attempt fails because the user is locked, {@link MicropayLoginLockoutExpiry} may lift a lock that has
 * expired; the attempt is then tried once more against the unlocked user. Normal sign-ins pay nothing for this.
 */
@Component
public class MicropayAuthenticationEventsPostProcessor implements BeanPostProcessor, ApplicationEventPublisherAware {

    static final String PROVIDER_BEAN_NAME = "customAuthenticationProvider";

    private final ObjectProvider<MicropayLoginLockoutExpiry> lockoutExpiry;
    private AuthenticationEventPublisher authenticationEventPublisher;

    public MicropayAuthenticationEventsPostProcessor(final ObjectProvider<MicropayLoginLockoutExpiry> lockoutExpiry) {
        this.lockoutExpiry = lockoutExpiry;
    }

    @Override
    public void setApplicationEventPublisher(final ApplicationEventPublisher applicationEventPublisher) {
        this.authenticationEventPublisher = new DefaultAuthenticationEventPublisher(applicationEventPublisher);
    }

    @Override
    public Object postProcessAfterInitialization(final Object bean, final String beanName) {
        if (!PROVIDER_BEAN_NAME.equals(beanName) || !(bean instanceof AuthenticationProvider)) {
            return bean;
        }
        // looked up per locked attempt: a bean post-processor must not pull repositories in at startup
        final Predicate<Authentication> unlockIfExpired = attempt -> {
            final MicropayLoginLockoutExpiry expiry = lockoutExpiry.getIfAvailable();
            return expiry != null && expiry.unlockIfExpired(attempt);
        };
        return publishingProxy((AuthenticationProvider) bean, authenticationEventPublisher, unlockIfExpired);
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
