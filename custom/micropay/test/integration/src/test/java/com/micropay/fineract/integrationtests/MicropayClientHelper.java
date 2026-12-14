/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.integrationtests;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.feign.services.IdentityTypeApi;
import org.apache.fineract.client.models.IdentityTypeData;
import org.apache.fineract.client.models.PostClientsIdentifier;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.integrationtests.client.feign.modules.ClientTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;

/**
 * Identifier-aware client creation. Micropay rejects a person client without at least one identifier, so fork tests
 * attach one that matches an active identity type.
 */
@Slf4j
public final class MicropayClientHelper {

    private static final String IDENTIFIER_PROBE = "AB1234CD5";
    private static volatile Long defaultIdentifierDocumentTypeId;
    private static volatile Pattern defaultIdentifierPattern;

    private MicropayClientHelper() {}

    public static PostClientsResponse createClient(final PostClientsRequest request) {
        return ok(() -> FineractFeignClientHelper.getFineractFeignClient().clients().createClient(withDefaultIdentifierIfPerson(request)));
    }

    public static Long defaultIdentifierDocumentTypeId() {
        ensureDefaultIdentityType();
        return defaultIdentifierDocumentTypeId;
    }

    public static String randomIdentifierKey() {
        ensureDefaultIdentityType();
        for (int attempt = 0; attempt < 100; attempt++) {
            final String candidate = Utils.uniqueRandomStringGenerator("", 9).toUpperCase();
            if (defaultIdentifierPattern == null || defaultIdentifierPattern.matcher(candidate).matches()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate an identifier key matching " + defaultIdentifierPattern);
    }

    public static PostClientsIdentifier defaultClientIdentifier() {
        return new PostClientsIdentifier().documentTypeId(defaultIdentifierDocumentTypeId()).documentKey(randomIdentifierKey())
                .status("Active").description("integration-test identifier");
    }

    public static HashMap<String, Object> defaultClientIdentifierAsMap() {
        final HashMap<String, Object> identifier = new HashMap<>();
        identifier.put("documentTypeId", defaultIdentifierDocumentTypeId());
        identifier.put("documentKey", randomIdentifierKey());
        identifier.put("status", "Active");
        identifier.put("description", "integration-test identifier");
        return identifier;
    }

    public static PostClientsRequest withDefaultIdentifierIfPerson(final PostClientsRequest request) {
        if (request != null && ClientTestData.LEGAL_FORM_PERSON.equals(request.getLegalFormId())
                && (request.getClientIdentifiers() == null || request.getClientIdentifiers().isEmpty())) {
            request.clientIdentifiers(new ArrayList<>(List.of(defaultClientIdentifier())));
        }
        return request;
    }

    public static String clientIdentifiersJson() {
        return "\"clientIdentifiers\": [{ \"documentTypeId\": " + defaultIdentifierDocumentTypeId() + ", \"documentKey\": \""
                + randomIdentifierKey() + "\", \"status\": \"Active\", \"description\": \"integration-test identifier\" }]";
    }

    private static synchronized void ensureDefaultIdentityType() {
        if (defaultIdentifierDocumentTypeId != null) {
            return;
        }
        final List<IdentityTypeData> identityTypes = ok(
                () -> FineractFeignClientHelper.getFineractFeignClient().create(IdentityTypeApi.class).retrieveAllIdentityTypes());
        IdentityTypeData chosen = null;
        Pattern chosenPattern = null;
        for (final IdentityTypeData identityType : identityTypes) {
            if (!"ACTIVE".equalsIgnoreCase(identityType.getStatus())) {
                continue;
            }
            final String regex = identityType.getValidationRegex();
            if (regex == null || regex.isBlank()) {
                chosen = identityType;
                chosenPattern = null;
                break;
            }
            final Pattern pattern = Pattern.compile(regex);
            if (pattern.matcher(IDENTIFIER_PROBE).matches()) {
                chosen = identityType;
                chosenPattern = pattern;
                break;
            }
        }
        if (chosen == null) {
            throw new IllegalStateException("No ACTIVE identity type accepts a 9-character alphanumeric key; seed one via /identitytypes "
                    + "(found: " + identityTypes + ")");
        }
        defaultIdentifierPattern = chosenPattern;
        defaultIdentifierDocumentTypeId = chosen.getCodeValueId();
        log.info("Default client identifier type for Micropay integration tests: {} (codeValueId {})", chosen.getCodeValueName(),
                defaultIdentifierDocumentTypeId);
    }
}
