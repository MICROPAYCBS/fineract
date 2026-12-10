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

import io.sentry.Hint;
import io.sentry.SentryEvent;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class FineractSentryBeforeSendCallbackTest {

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MDC.clear();
    }

    @Test
    void enrichEventAddsTenantAndCorrelationTags() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MDC.put("correlationId", "corr-123");

        SentryEvent event = new SentryEvent();
        new FineractSentryBeforeSendCallback().execute(event, new Hint());

        Assertions.assertEquals("default", event.getTag("tenant"));
        Assertions.assertEquals("corr-123", event.getTag("correlationId"));
    }
}
