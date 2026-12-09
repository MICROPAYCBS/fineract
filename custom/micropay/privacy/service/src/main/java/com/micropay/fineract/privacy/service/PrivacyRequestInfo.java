/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.service;

import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.MDC;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Where the current request came from, for the access log. */
public final class PrivacyRequestInfo {

    /** The MDC key CorrelationHeaderFilter stores the request's correlation id under. */
    private static final String CORRELATION_ID_KEY = "correlationId";

    private PrivacyRequestInfo() {}

    /**
     * The caller's address: the first X-Forwarded-For address (the staff app passes its user's address on), else the
     * address the request came from.
     */
    public static String ipAddress(String forwardedFor) {
        if (StringUtils.isNotBlank(forwardedFor)) {
            return StringUtils.trim(StringUtils.substringBefore(forwardedFor, ","));
        }
        final RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            final HttpServletRequest request = servlet.getRequest();
            final String forwarded = request.getHeader("X-Forwarded-For");
            if (StringUtils.isNotBlank(forwarded)) {
                return StringUtils.trim(StringUtils.substringBefore(forwarded, ","));
            }
            return request.getRemoteAddr();
        }
        return null;
    }

    public static String correlationId() {
        return MDC.get(CORRELATION_ID_KEY);
    }
}
