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
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.micropay.fineract.privacy.mask.PiiMasker;
import com.micropay.fineract.privacy.mask.PrivacyPaths;
import com.micropay.fineract.privacy.mask.PrivacyTarget;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import com.micropay.fineract.privacy.service.PrivacyRequestInfo;
import com.micropay.fineract.privacy.service.PrivacySettings;
import jakarta.annotation.Priority;
import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.stereotype.Component;

/**
 * Notes requests that read clients' personal data (for masking and the access log), and refuses writes that would save
 * a masked value back over the real one.
 */
@Provider
@Component
@Priority(Priorities.USER)
@RequiredArgsConstructor
public class PrivacyRequestFilter implements ContainerRequestFilter {

    private final PrivacySettings settings;
    private final PlatformSecurityContext context;
    private final PrivacyAccessService accessService;

    @Override
    public void filter(ContainerRequestContext request) throws IOException {
        if (!settings.isEnabled()) {
            return;
        }
        final String path = request.getUriInfo().getPath();
        final String method = request.getMethod();
        if (HttpMethod.GET.equals(method)) {
            noteRead(request, path);
        } else if ((HttpMethod.POST.equals(method) || HttpMethod.PUT.equals(method) || "PATCH".equals(method))
                && PrivacyPaths.isWriteWithPersonalData(path) && isJson(request.getMediaType())) {
            refuseMaskedValues(request);
        }
    }

    private void noteRead(ContainerRequestContext request, String path) {
        PrivacyTarget target = PrivacyPaths.forRead(path);
        if (target == null) {
            return;
        }
        final AppUser user = context.getAuthenticatedUserIfPresent();
        if (user == null) {
            return;
        }
        switch (target.kind()) {
            case DATATABLE -> {
                if (!accessService.isClientDatatable(target.subjectId())) {
                    return;
                }
            }
            case REPORT -> {
                if ("true".equalsIgnoreCase(request.getUriInfo().getQueryParameters().getFirst("parameterType"))) {
                    return;
                }
            }
            case FILE -> {
                if (target.clientId() == null && target.subjectId() != null) {
                    final Long clientId = accessService.clientOfIdentifier(Long.valueOf(target.subjectId()));
                    if (clientId == null) {
                        return;
                    }
                    target = new PrivacyTarget(target.kind(), target.item(), clientId, target.subjectId(), target.blocked());
                }
            }
            default -> {
                // client data: masked by field name
            }
        }
        request.setProperty(PrivacyRequestState.PROPERTY,
                new PrivacyRequestState(target, user.getId(), accessService.seesAllPersonalData(user),
                        PrivacyRequestInfo.ipAddress(request.getHeaderString("X-Forwarded-For")), PrivacyRequestInfo.correlationId()));
    }

    private void refuseMaskedValues(ContainerRequestContext request) throws IOException {
        final byte[] body;
        try (InputStream in = request.getEntityStream()) {
            body = in.readAllBytes();
        }
        request.setEntityStream(new ByteArrayInputStream(body));
        if (body.length == 0) {
            return;
        }
        final Set<String> fields = new LinkedHashSet<>();
        try {
            maskedFields(null, JsonParser.parseString(new String(body, StandardCharsets.UTF_8)), fields);
        } catch (JsonSyntaxException e) {
            return; // Fineract reports malformed JSON itself
        }
        if (!fields.isEmpty()) {
            request.abortWith(Response.status(Response.Status.BAD_REQUEST).type(MediaType.APPLICATION_JSON)
                    .entity(MaskedValueError.json(fields)).build());
        }
    }

    private static void maskedFields(String name, JsonElement element, Set<String> fields) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                maskedFields(entry.getKey(), entry.getValue(), fields);
            }
        } else if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(item -> maskedFields(name, item, fields));
        } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString() && PiiMasker.isMasked(element.getAsString())) {
            fields.add(name == null ? "body" : name);
        }
    }

    private static boolean isJson(MediaType type) {
        return type == null || MediaType.APPLICATION_JSON_TYPE.isCompatible(type);
    }
}
