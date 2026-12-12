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

import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ApplicationEventPublisherAware;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.DefaultAuthenticationEventPublisher;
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
 */
@Component
public class MicropayAuthenticationEventsPostProcessor implements BeanPostProcessor, ApplicationEventPublisherAware {

    static final String PROVIDER_BEAN_NAME = "customAuthenticationProvider";

    private AuthenticationEventPublisher authenticationEventPublisher;

    @Override
    public void setApplicationEventPublisher(final ApplicationEventPublisher applicationEventPublisher) {
        this.authenticationEventPublisher = new DefaultAuthenticationEventPublisher(applicationEventPublisher);
    }

    @Override
    public Object postProcessAfterInitialization(final Object bean, final String beanName) {
        if (!PROVIDER_BEAN_NAME.equals(beanName) || !(bean instanceof AuthenticationProvider)) {
            return bean;
        }
        return publishingProxy((AuthenticationProvider) bean, authenticationEventPublisher);
    }

    /** A subclass proxy, so callers that inject the concrete provider type still get it. */
    static Object publishingProxy(final AuthenticationProvider provider, final AuthenticationEventPublisher publisher) {
        final ProxyFactory proxyFactory = new ProxyFactory(provider);
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAdvice((MethodInterceptor) invocation -> {
            if (!"authenticate".equals(invocation.getMethod().getName()) || invocation.getArguments().length != 1
                    || !(invocation.getArguments()[0] instanceof Authentication attempt)) {
                return invocation.proceed();
            }
            final Object result;
            try {
                result = invocation.proceed();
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
