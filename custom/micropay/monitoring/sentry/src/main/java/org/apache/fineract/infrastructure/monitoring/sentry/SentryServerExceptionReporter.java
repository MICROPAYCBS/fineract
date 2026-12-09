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

import org.apache.fineract.infrastructure.core.monitoring.ServerExceptionReporter;
import org.springframework.stereotype.Component;

@Component
public class SentryServerExceptionReporter implements ServerExceptionReporter {

    @Override
    public String reportServerError(Throwable exception, int httpStatus, String httpMethod, String requestPath) {
        return FineractSentrySupport.captureServerError(exception, httpStatus, httpMethod, requestPath);
    }
}
