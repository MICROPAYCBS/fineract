/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.core.filters;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Answers HTTP 400 when a servlet filter finds that the request body is not valid, i.e. before the JAX-RS layer and its
 * {@code InvalidJsonExceptionMapper} are reached. Without it the container answers HTTP 500 and logs a server error.
 *
 * Like {@link DatabaseUnavailableFilter} it runs just ahead of the Spring Security filter chain, so one place covers
 * the Basic, OAuth2 and OIDC chains.
 */
@Slf4j
public class InvalidJsonRequestFilter extends OncePerRequestFilter implements Ordered {

    public static final int ORDER = DatabaseUnavailableFilter.ORDER;
    public static final String MESSAGE_CODE = "error.msg.invalid.request.body";
    public static final String MESSAGE = "The JSON provided in the body of the request is invalid or missing.";

    @Override
    protected void doFilterInternal(final HttpServletRequest request, final HttpServletResponse response, final FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (InvalidJsonException e) {
            if (response.isCommitted()) {
                throw e;
            }
            // The parser's own message can quote the body, so only its type is logged
            log.warn("Invalid JSON in the body of {} {} ({})", request.getMethod(), request.getRequestURI(),
                    e.getCause() == null ? "missing or incomplete content" : e.getCause().getClass().getSimpleName());
            response.resetBuffer();
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(ApiGlobalErrorResponse.badClientRequest(MESSAGE_CODE, MESSAGE).toJson());
        }
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
