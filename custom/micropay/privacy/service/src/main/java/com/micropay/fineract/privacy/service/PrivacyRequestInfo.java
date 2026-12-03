/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
