/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.core.monitoring;

/**
 * Optional hook for reporting mapped HTTP 5xx API failures to external monitoring.
 */
public interface ServerExceptionReporter {

    /**
     * @return Sentry event id when sent, otherwise {@code null}
     */
    String reportServerError(Throwable exception, int httpStatus, String httpMethod, String requestPath);
}
