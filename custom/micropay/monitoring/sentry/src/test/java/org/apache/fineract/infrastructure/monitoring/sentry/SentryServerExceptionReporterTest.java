/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.monitoring.sentry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.sentry.Hint;
import io.sentry.IScope;
import io.sentry.ScopeCallback;
import io.sentry.Sentry;
import io.sentry.SentryEvent;
import io.sentry.protocol.SentryId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.slf4j.MDC;
import org.springframework.test.util.ReflectionTestUtils;

/** Which errors are sent to Sentry, and what is sent with them. Nothing leaves the machine: Sentry itself is mocked. */
class SentryServerExceptionReporterTest {

    private final SentryServerExceptionReporter reporter = new SentryServerExceptionReporter();
    private final IScope scope = mock(IScope.class);
    private final SentryId eventId = new SentryId();
    private MockedStatic<Sentry> sentry;

    @BeforeEach
    void setUp() {
        this.sentry = Mockito.mockStatic(Sentry.class);
        this.sentry.when(Sentry::isEnabled).thenReturn(true);
        this.sentry.when(() -> Sentry.captureException(any(Throwable.class), any(ScopeCallback.class))).thenAnswer(call -> {
            call.<ScopeCallback>getArgument(1).run(this.scope);
            return this.eventId;
        });
    }

    @AfterEach
    void tearDown() {
        this.sentry.close();
        ThreadLocalContextUtil.reset();
        MDC.clear();
    }

    private void verifyNothingSent() {
        this.sentry.verify(() -> Sentry.captureException(any(Throwable.class), any(ScopeCallback.class)), never());
    }

    @Test
    void aServerErrorIsSentWithItsRequestTenantAndCorrelation() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MDC.put("correlationId", "corr-123");

        assertThat(this.reporter.reportServerError(new IllegalStateException("boom"), 500, "POST", "/clients"))
                .isEqualTo(this.eventId.toString());

        verify(this.scope).setTag("http.status_code", "500");
        verify(this.scope).setTag("http.method", "POST");
        verify(this.scope).setExtra("request.path", "/clients");
        verify(this.scope).setTag("tenant", "default");
        verify(this.scope).setTag("correlationId", "corr-123");
    }

    @Test
    void whatIsNotKnownIsLeftOut() {
        this.reporter.reportServerError(new StackOverflowError(), 503, null, null);

        verify(this.scope).setTag("http.status_code", "503");
        verify(this.scope, never()).setTag(eq("http.method"), any());
        verify(this.scope, never()).setTag(eq("tenant"), any());
        verify(this.scope, never()).setTag(eq("correlationId"), any());
        verify(this.scope, never()).setExtra(anyString(), anyString());

        final SentryEvent event = new FineractSentryBeforeSendCallback().execute(new SentryEvent(), new Hint());
        assertThat(event.getTag("tenant")).isNull();
        assertThat(event.getTag("correlationId")).isNull();
    }

    @Test
    void clientErrorsMissingErrorsAndASwitchedOffSentrySendNothing() {
        assertThat(this.reporter.reportServerError(new IllegalStateException(), 499, "GET", "/")).isNull();
        assertThat(this.reporter.reportServerError(null, 500, "GET", "/")).isNull();
        this.sentry.when(Sentry::isEnabled).thenReturn(false);
        assertThat(this.reporter.reportServerError(new IllegalStateException(), 500, "GET", "/")).isNull();

        verifyNothingSent();
    }

    @Test
    void anErrorThatSentryDoesNotTakeHasNoId() {
        this.sentry.when(() -> Sentry.captureException(any(Throwable.class), any(ScopeCallback.class))).thenReturn(null);

        assertThat(this.reporter.reportServerError(new IllegalStateException(), 500, "GET", "/")).isNull();
    }

    @ParameterizedTest
    @CsvSource(value = { "null, true", "' ', true", "https://key@sentry.invalid/1, true",
            "https://key@sentry.invalid/1, false" }, nullValues = "null")
    void theServerStartsWhateverTheSentrySettings(final String dsn, final boolean enabled) {
        this.sentry.when(Sentry::isEnabled).thenReturn(enabled);
        final SentryStartupDiagnostics diagnostics = new SentryStartupDiagnostics();
        ReflectionTestUtils.setField(diagnostics, "configuredDsn", dsn);

        assertThatCode(diagnostics::afterPropertiesSet).doesNotThrowAnyException();
    }
}
