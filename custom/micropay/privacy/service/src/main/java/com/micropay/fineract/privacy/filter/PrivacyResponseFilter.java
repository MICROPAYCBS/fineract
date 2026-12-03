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
package com.micropay.fineract.privacy.filter;

import com.micropay.fineract.privacy.mask.PrivacyTarget;
import com.micropay.fineract.privacy.mask.PrivacyTarget.Kind;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * For a successful read of clients' personal data: withholds photos and document files from users who may not see the
 * client's data, marks the body for masking, and logs the view.
 */
@Slf4j
@Provider
@Component
@Priority(Priorities.USER)
@RequiredArgsConstructor
public class PrivacyResponseFilter implements ContainerResponseFilter {

    private final PrivacyAccessService accessService;
    private final PrivacyAccessLogService accessLogService;

    @Override
    public void filter(ContainerRequestContext request, ContainerResponseContext response) {
        if (!(request.getProperty(PrivacyRequestState.PROPERTY) instanceof PrivacyRequestState state)
                || response.getStatus() != Response.Status.OK.getStatusCode()) {
            return;
        }
        final PrivacyTarget target = state.target();
        final Long clientId = target.clientId();
        final boolean masked = !state.seesAll() && (clientId == null || accessService.revealedUntil(state.userId(), clientId) == null);
        request.setProperty(PrivacyRequestState.MASKED_PROPERTY, masked);

        if (target.blocked() && masked) {
            response.setStatus(Response.Status.FORBIDDEN.getStatusCode());
            response.getHeaders().remove(HttpHeaders.CONTENT_DISPOSITION);
            response.getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
            response.setEntity(MaskedValueError.hidden(), new java.lang.annotation.Annotation[0], MediaType.APPLICATION_JSON_TYPE);
            return;
        }
        final boolean process = switch (target.kind()) {
            case CLIENT -> clientId == null || masked; // an external id: the body says which client
            case CLIENT_LIST -> !state.seesAll();
            case DATATABLE -> masked;
            case REPORT -> true; // logged only when it has personal data columns
            case FILE -> false;
        };
        request.setProperty(PrivacyRequestState.PROCESS_PROPERTY, process);
        if (clientId != null && target.kind() != Kind.CLIENT_LIST) {
            log(state, clientId, target.kind() == Kind.DATATABLE ? target.subjectId() : null, masked);
        }
    }

    private void log(PrivacyRequestState state, Long clientId, String detail, boolean masked) {
        try {
            accessLogService.record(state.userId(), clientId, state.target().item(), detail, masked, state.ipAddress(),
                    state.correlationId());
        } catch (RuntimeException e) {
            // The view is not refused when the log cannot be written; the error is reported for operations to follow
            // up.
            log.error("Privacy access log not written: user {} client {} item {}", state.userId(), clientId, state.target().item(), e);
        }
    }
}
