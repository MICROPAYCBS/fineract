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

import io.sentry.Sentry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class SentryStartupDiagnostics implements InitializingBean {

    @Value("${sentry.dsn:}")
    private String configuredDsn;

    @Override
    public void afterPropertiesSet() {
        boolean dsnConfigured = configuredDsn != null && !configuredDsn.isBlank();
        if (!dsnConfigured) {
            log.info("Sentry is disabled (sentry.dsn / SENTRY_DSN is not configured)");
            return;
        }
        log.info("Sentry DSN is configured; SDK enabled={}", Sentry.isEnabled());
        if (!Sentry.isEnabled()) {
            log.warn("Sentry DSN is set but Sentry.isEnabled() is false — check SENTRY_ENABLED and startup logs");
        }
    }
}
