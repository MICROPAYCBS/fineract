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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.micropay.fineract.privacy.mask.PiiMasker;
import com.micropay.fineract.privacy.mask.PrivacyTarget;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import com.micropay.fineract.privacy.service.PrivacySettings;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.ext.Provider;
import jakarta.ws.rs.ext.WriterInterceptor;
import jakarta.ws.rs.ext.WriterInterceptorContext;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Masks clients' personal data in response bodies (JSON, and CSV report exports) as they are written, whatever the
 * resource returned (a String or an object Jersey serialises).
 */
@Slf4j
@Provider
@Component
@Priority(Priorities.USER)
@RequiredArgsConstructor
public class PrivacyWriterInterceptor implements WriterInterceptor {

    private static final MediaType CSV = new MediaType("text", "csv");

    private final PrivacySettings settings;
    private final PrivacyAccessService accessService;
    private final PrivacyAccessLogService accessLogService;

    @Override
    public void aroundWriteTo(WriterInterceptorContext context) throws IOException {
        if (!(context.getProperty(PrivacyRequestState.PROPERTY) instanceof PrivacyRequestState state)
                || !Boolean.TRUE.equals(context.getProperty(PrivacyRequestState.PROCESS_PROPERTY))) {
            context.proceed();
            return;
        }
        final MediaType type = context.getMediaType();
        final boolean json = type == null || MediaType.APPLICATION_JSON_TYPE.isCompatible(type);
        final boolean csv = type != null && CSV.isCompatible(type);
        if (!json && !csv) {
            context.proceed();
            return;
        }
        final OutputStream original = context.getOutputStream();
        final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        context.setOutputStream(buffer);
        try {
            context.proceed();
        } finally {
            context.setOutputStream(original);
        }
        final boolean masked = Boolean.TRUE.equals(context.getProperty(PrivacyRequestState.MASKED_PROPERTY));
        final String body = buffer.toString(StandardCharsets.UTF_8);
        String result;
        try {
            result = json ? maskJson(state, masked, body) : maskCsv(state, masked, body);
        } catch (JsonSyntaxException | IllegalStateException e) {
            log.warn("Privacy masking could not read the response of {}: {}", state.target(), e.getMessage());
            result = masked ? MaskedValueError.hidden() : body;
        }
        context.getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
        original.write(result.getBytes(StandardCharsets.UTF_8));
    }

    private String maskJson(PrivacyRequestState state, boolean masked, String body) {
        final PrivacyTarget target = state.target();
        final JsonElement element = JsonParser.parseString(body);
        switch (target.kind()) {
            case CLIENT -> {
                if (target.clientId() == null) {
                    final Long clientId = element.isJsonObject() ? PiiMasker.clientId(element.getAsJsonObject()) : null;
                    final boolean hide = !state.seesAll()
                            && (clientId == null || accessService.revealedUntil(state.userId(), clientId) == null);
                    if (clientId != null) {
                        log(state, clientId, null, hide);
                    }
                    if (!hide) {
                        return body;
                    }
                }
                PiiMasker.maskClientData(element);
            }
            case CLIENT_LIST -> {
                final Set<Long> revealed = accessService.revealedClients(state.userId(), clientIds(element));
                PiiMasker.maskClientList(element, id -> !revealed.contains(id));
            }
            case DATATABLE -> {
                final String table = target.subjectId();
                PiiMasker.maskColumns(element, column -> settings.isPersonalDatatableColumn(table, column));
            }
            case REPORT -> {
                final Set<String> columns = masked ? PiiMasker.maskColumns(element, settings::isPersonalReportColumn)
                        : PiiMasker.maskColumns(element.deepCopy(), settings::isPersonalReportColumn);
                if (columns.isEmpty()) {
                    return body;
                }
                log(state, null, target.subjectId(), masked);
                if (!masked) {
                    return body;
                }
            }
            default -> {
                return body;
            }
        }
        return element.toString();
    }

    private String maskCsv(PrivacyRequestState state, boolean masked, String body) {
        if (state.target().kind() != PrivacyTarget.Kind.REPORT) {
            return body;
        }
        final Predicate<String> personal = settings::isPersonalReportColumn;
        final Set<String> columns = new LinkedHashSet<>();
        final String result = PiiMasker.maskCsv(body, personal, columns);
        if (columns.isEmpty()) {
            return body;
        }
        log(state, null, state.target().subjectId() + " (CSV)", masked);
        return masked ? result : body;
    }

    private static List<Long> clientIds(JsonElement element) {
        final List<Long> ids = new ArrayList<>();
        final Iterable<JsonElement> items = element.isJsonArray() ? element.getAsJsonArray()
                : element.isJsonObject() && element.getAsJsonObject().has("pageItems")
                        && element.getAsJsonObject().get("pageItems").isJsonArray() ? element.getAsJsonObject().getAsJsonArray("pageItems")
                                : List.of();
        for (JsonElement item : items) {
            if (item.isJsonObject()) {
                final Long id = PiiMasker.clientId((JsonObject) item);
                if (id != null) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    private void log(PrivacyRequestState state, Long clientId, String detail, boolean masked) {
        try {
            accessLogService.record(state.userId(), clientId, state.target().item(), detail, masked, state.ipAddress(),
                    state.correlationId());
        } catch (RuntimeException e) {
            log.error("Privacy access log not written: user {} item {}", state.userId(), state.target().item(), e);
        }
    }
}
