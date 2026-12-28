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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.Response;
import java.util.function.Predicate;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.apache.fineract.infrastructure.security.service.LoginAttemptEventListener;
import org.apache.fineract.infrastructure.security.service.TemporaryPasswordAwareAuthenticationProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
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

    private final InMemoryUserDetailsManager lockedUsers = new InMemoryUserDetailsManager(
            User.withUsername("teller").password("{noop}right-password").roles("STAFF").accountLocked(true).build());

    private DaoAuthenticationProvider proxiedLocked(final Predicate<Authentication> unlockIfExpired) {
        final DaoAuthenticationProvider provider = new TemporaryPasswordAwareAuthenticationProvider(lockedUsers);
        provider.setPasswordEncoder(PasswordEncoderFactories.createDelegatingPasswordEncoder());
        return assertInstanceOf(DaoAuthenticationProvider.class,
                MicropayAuthenticationEventsPostProcessor.publishingProxy(provider, publisher, unlockIfExpired));
    }

    private boolean unlock(final Authentication unused) {
        lockedUsers.updateUser(User.withUsername("teller").password("{noop}right-password").roles("STAFF").build());
        return true;
    }

    @Test
    void aLockStillRunningFailsAsLocked() {
        final UsernamePasswordAuthenticationToken attempt = new UsernamePasswordAuthenticationToken("teller", "right-password");

        assertThrows(LockedException.class, () -> proxiedLocked(a -> false).authenticate(attempt));

        verify(publisher).publishAuthenticationFailure(any(LockedException.class), eq(attempt));
    }

    @Test
    void anExpiredLockIsLiftedAndTheAttemptRetried() {
        final Authentication result = proxiedLocked(this::unlock)
                .authenticate(new UsernamePasswordAuthenticationToken("teller", "right-password"));

        assertTrue(result.isAuthenticated());
        verify(publisher).publishAuthenticationSuccess(result);
        verify(publisher, never()).publishAuthenticationFailure(any(), any());
    }

    @Test
    void aWrongPasswordAfterTheLockExpiresCountsAsANormalFailure() {
        final UsernamePasswordAuthenticationToken attempt = new UsernamePasswordAuthenticationToken("teller", "wrong");

        assertThrows(BadCredentialsException.class, () -> proxiedLocked(this::unlock).authenticate(attempt));

        verify(publisher).publishAuthenticationFailure(any(BadCredentialsException.class), eq(attempt));
    }

    @Test
    void otherMethodsPassThroughWithoutEvents() {
        assertTrue(proxied().supports(UsernamePasswordAuthenticationToken.class));
        verifyNoInteractions(publisher);
    }

    private final LoginAttemptEventListener counter = mock(LoginAttemptEventListener.class);
    private final MicropayLoginLockoutExpiry expiry = mock(MicropayLoginLockoutExpiry.class);

    @SuppressWarnings("unchecked")
    private MicropayAuthenticationEventsPostProcessor postProcessor() {
        final ObjectProvider<LoginAttemptEventListener> counterProvider = mock(ObjectProvider.class);
        when(counterProvider.getIfAvailable()).thenReturn(counter);
        final ObjectProvider<MicropayLoginLockoutExpiry> expiryProvider = mock(ObjectProvider.class);
        when(expiryProvider.getIfAvailable()).thenReturn(expiry);
        return new MicropayAuthenticationEventsPostProcessor(counterProvider, expiryProvider);
    }

    private DaoAuthenticationProvider wrapped() {
        return assertInstanceOf(DaoAuthenticationProvider.class, postProcessor().postProcessAfterInitialization(realProvider(),
                MicropayAuthenticationEventsPostProcessor.PROVIDER_BEAN_NAME));
    }

    @Test
    void onlyTheCustomProviderBeanIsWrapped() {
        final DaoAuthenticationProvider provider = realProvider();

        assertSame(provider, postProcessor().postProcessAfterInitialization(provider, "someOtherProvider"));
        wrapped();
    }

    @Test
    void aFailureReachesBothListenersBeforeTheCallReturns() {
        assertThrows(BadCredentialsException.class, () -> wrapped().authenticate(new UsernamePasswordAuthenticationToken("teller", "x")));

        // Mockito records calls synchronously: had the event gone to a thread pool, these could not be verified here
        verify(counter).onAuthenticationFailure(any(AuthenticationFailureBadCredentialsEvent.class));
        verify(expiry).onAuthenticationFailure(any(AuthenticationFailureBadCredentialsEvent.class));
    }

    @Test
    void aSuccessReachesTheCounter() {
        wrapped().authenticate(new UsernamePasswordAuthenticationToken("teller", "right-password"));

        verify(counter).onAuthenticationSuccess(any(AuthenticationSuccessEvent.class));
        verify(expiry, never()).onAuthenticationFailure(any());
    }

    @Test
    void aListenerErrorDoesNotChangeTheSignInOutcome() {
        doThrow(new IllegalStateException("no tenant")).when(counter).onAuthenticationSuccess(any());

        assertTrue(wrapped().authenticate(new UsernamePasswordAuthenticationToken("teller", "right-password")).isAuthenticated());
    }

    @SuppressWarnings("unchecked")
    private static MicropayAuthenticationEventsPostProcessor withoutListeners() {
        return new MicropayAuthenticationEventsPostProcessor(mock(ObjectProvider.class), mock(ObjectProvider.class));
    }

    @Test
    void aBeanOfThatNameThatIsNoProviderIsLeftAlone() {
        final Object other = new Object();

        assertSame(other,
                withoutListeners().postProcessAfterInitialization(other, MicropayAuthenticationEventsPostProcessor.PROVIDER_BEAN_NAME));
    }

    @Test
    void signingInWorksBeforeTheListenersExist() {
        final DaoAuthenticationProvider early = assertInstanceOf(DaoAuthenticationProvider.class, withoutListeners()
                .postProcessAfterInitialization(realProvider(), MicropayAuthenticationEventsPostProcessor.PROVIDER_BEAN_NAME));

        assertTrue(early.authenticate(new UsernamePasswordAuthenticationToken("teller", "right-password")).isAuthenticated());
        assertThrows(BadCredentialsException.class, () -> early.authenticate(new UsernamePasswordAuthenticationToken("teller", "x")));

        final DaoAuthenticationProvider locked = new TemporaryPasswordAwareAuthenticationProvider(lockedUsers);
        locked.setPasswordEncoder(PasswordEncoderFactories.createDelegatingPasswordEncoder());
        final DaoAuthenticationProvider earlyLocked = assertInstanceOf(DaoAuthenticationProvider.class,
                withoutListeners().postProcessAfterInitialization(locked, MicropayAuthenticationEventsPostProcessor.PROVIDER_BEAN_NAME));
        assertThrows(LockedException.class,
                () -> earlyLocked.authenticate(new UsernamePasswordAuthenticationToken("teller", "right-password")));
    }

    @Test
    void anExpiredLockIsLiftedThroughTheWrappedProvider() {
        when(expiry.unlockIfExpired(any())).thenAnswer(call -> unlock(call.getArgument(0)));
        final DaoAuthenticationProvider provider = new TemporaryPasswordAwareAuthenticationProvider(lockedUsers);
        provider.setPasswordEncoder(PasswordEncoderFactories.createDelegatingPasswordEncoder());
        final DaoAuthenticationProvider wrappedProvider = assertInstanceOf(DaoAuthenticationProvider.class, postProcessor()
                .postProcessAfterInitialization(provider, MicropayAuthenticationEventsPostProcessor.PROVIDER_BEAN_NAME));

        assertTrue(wrappedProvider.authenticate(new UsernamePasswordAuthenticationToken("teller", "right-password")).isAuthenticated());
        verify(counter).onAuthenticationSuccess(any(AuthenticationSuccessEvent.class));
    }

    @Test
    void otherEventsAndCallsWithoutAnAttemptAreNotCounted() {
        postProcessor().deliver("something else");
        assertThrows(IllegalArgumentException.class, () -> proxied().authenticate(null));

        verifyNoInteractions(counter, expiry, publisher);
    }

    /** The same answer as a wrong password, so nobody learns that the user exists. */
    @Test
    void aLockedUserGetsTheAnswerOfAWrongPassword() {
        final Response response = new LockedExceptionMapper().toResponse(new LockedException("locked"));

        assertEquals(401, response.getStatus());
        assertEquals("error.msg.not.authenticated", ((ApiGlobalErrorResponse) response.getEntity()).getUserMessageGlobalisationCode());
    }
}
