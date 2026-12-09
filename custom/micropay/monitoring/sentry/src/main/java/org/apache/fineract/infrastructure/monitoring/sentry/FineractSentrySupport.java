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

import io.sentry.IScope;
import io.sentry.Sentry;
import io.sentry.SentryEvent;
import io.sentry.protocol.SentryId;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.slf4j.MDC;

final class FineractSentrySupport {

    private FineractSentrySupport() {}

    static String captureServerError(Throwable exception, int httpStatus, String httpMethod, String requestPath) {
        if (!Sentry.isEnabled() || exception == null || httpStatus < 500) {
            return null;
        }

        Throwable reportable = toReportableThrowable(exception);
        SentryId eventId = Sentry.captureException(reportable, scope -> applyRequestContext(scope, httpStatus, httpMethod, requestPath));
        return eventId != null ? eventId.toString() : null;
    }

    static void enrichEvent(SentryEvent event) {
        applyRequestContext(event);
    }

    private static Throwable toReportableThrowable(Throwable exception) {
        if (exception instanceof Exception ex) {
            return ErrorHandler.findMostSpecificException(ex);
        }
        return exception;
    }

    private static void applyRequestContext(IScope scope, int httpStatus, String httpMethod, String requestPath) {
        scope.setTag("http.status_code", String.valueOf(httpStatus));
        scope.setTag("surface", "jersey-api");
        if (httpMethod != null) {
            scope.setTag("http.method", httpMethod);
        }
        if (requestPath != null) {
            scope.setExtra("request.path", requestPath);
        }
        applyFineractContext(scope);
    }

    private static void applyRequestContext(SentryEvent event) {
        var tenant = ThreadLocalContextUtil.getTenant();
        if (tenant != null) {
            event.setTag("tenant", tenant.getTenantIdentifier());
        }

        String correlationId = MDC.get("correlationId");
        if (correlationId != null) {
            event.setTag("correlationId", correlationId);
        }
    }

    private static void applyFineractContext(IScope scope) {
        var tenant = ThreadLocalContextUtil.getTenant();
        if (tenant != null) {
            scope.setTag("tenant", tenant.getTenantIdentifier());
        }

        String correlationId = MDC.get("correlationId");
        if (correlationId != null) {
            scope.setTag("correlationId", correlationId);
        }
    }
}
