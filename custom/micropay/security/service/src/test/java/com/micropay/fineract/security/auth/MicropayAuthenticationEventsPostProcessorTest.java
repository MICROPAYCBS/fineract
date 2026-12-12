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

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.apache.fineract.infrastructure.security.service.TemporaryPasswordAwareAuthenticationProvider;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

class MicropayAuthenticationEventsPostProcessorTest {

    private final AuthenticationEventPublisher publisher = mock(AuthenticationEventPublisher.class);

    private DaoAuthenticationProvider realProvider() {
        final DaoAuthenticationProvider provider = new TemporaryPasswordAwareAuthenticationProvider(
                new InMemoryUserDetailsManager(User.withUsername("teller").password("{noop}right-password").roles("STAFF").build()));
        provider.setPasswordEncoder(PasswordEncoderFactories.createDelegatingPasswordEncoder());
        return provider;
    }

    private DaoAuthenticationProvider proxied() {
        final Object proxy = MicropayAuthenticationEventsPostProcessor.publishingProxy(realProvider(), publisher);
        // the sign-in endpoint injects the concrete type
        return assertInstanceOf(DaoAuthenticationProvider.class, proxy);
    }

    @Test
    void aWrongPasswordPublishesOneFailure() {
        final UsernamePasswordAuthenticationToken attempt = new UsernamePasswordAuthenticationToken("teller", "wrong");

        assertThrows(BadCredentialsException.class, () -> proxied().authenticate(attempt));

        verify(publisher).publishAuthenticationFailure(any(BadCredentialsException.class), eq(attempt));
        verify(publisher, never()).publishAuthenticationSuccess(any());
    }

    @Test
    void theRightPasswordPublishesSuccess() {
        final Authentication result = proxied().authenticate(new UsernamePasswordAuthenticationToken("teller", "right-password"));

        assertTrue(result.isAuthenticated());
        verify(publisher).publishAuthenticationSuccess(result);
        verify(publisher, never()).publishAuthenticationFailure(any(), any());
    }

    @Test
    void basicAuthThroughTheProviderManagerAlsoPublishesOnce() {
        final ProviderManager manager = new ProviderManager(proxied());

        assertThrows(BadCredentialsException.class, () -> manager.authenticate(new UsernamePasswordAuthenticationToken("teller", "x")));

        verify(publisher).publishAuthenticationFailure(any(), any());
    }

    @Test
    void otherMethodsPassThroughWithoutEvents() {
        assertTrue(proxied().supports(UsernamePasswordAuthenticationToken.class));
        verifyNoInteractions(publisher);
    }

    @Test
    void onlyTheCustomProviderBeanIsWrapped() {
        final MicropayAuthenticationEventsPostProcessor postProcessor = new MicropayAuthenticationEventsPostProcessor();
        postProcessor.setApplicationEventPublisher(mock(ApplicationEventPublisher.class));
        final DaoAuthenticationProvider provider = realProvider();

        assertSame(provider, postProcessor.postProcessAfterInitialization(provider, "someOtherProvider"));
        assertInstanceOf(DaoAuthenticationProvider.class,
                postProcessor.postProcessAfterInitialization(provider, MicropayAuthenticationEventsPostProcessor.PROVIDER_BEAN_NAME));
    }
}
