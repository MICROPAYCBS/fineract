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

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.feign.services.ContactTypeApi;
import org.apache.fineract.client.feign.services.IdentityTypeApi;
import org.apache.fineract.client.models.ContactTypeData;
import org.apache.fineract.client.models.IdentityTypeData;
import org.apache.fineract.client.models.PostClientsContact;
import org.apache.fineract.client.models.PostClientsIdentifier;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.integrationtests.client.feign.modules.ClientTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;

/**
 * Client creation that satisfies Micropay's onboarding rules. Micropay rejects a person client without an identifier
 * and any active client without one contact of each mandatory contact type, so fork tests attach both.
 */
@Slf4j
public final class MicropayClientHelper {

    private static final String IDENTIFIER_PROBE = "AB1234CD5";
    private static volatile Long defaultIdentifierDocumentTypeId;
    private static volatile Pattern defaultIdentifierPattern;
    private static volatile List<ContactTypeData> mandatoryContactTypes;
    private static final Gson GSON = new Gson();

    private MicropayClientHelper() {}

    public static PostClientsResponse createClient(final PostClientsRequest request) {
        return ok(() -> FineractFeignClientHelper.getFineractFeignClient().clients().createClient(withOnboardingDefaults(request)));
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

    /**
     * Adds what Micropay requires to onboard a client: an identifier for a person, and one contact of each mandatory
     * contact type (any legal form). Parts the request already carries are left alone.
     */
    public static PostClientsRequest withOnboardingDefaults(final PostClientsRequest request) {
        if (request == null) {
            return null;
        }
        if (ClientTestData.LEGAL_FORM_PERSON.equals(request.getLegalFormId())
                && (request.getClientIdentifiers() == null || request.getClientIdentifiers().isEmpty())) {
            request.clientIdentifiers(new ArrayList<>(List.of(defaultClientIdentifier())));
        }
        if (request.getContacts() == null || request.getContacts().isEmpty()) {
            request.contacts(new ArrayList<>(mandatoryContacts()));
        }
        return request;
    }

    /** The same for a raw create-client JSON body (batch requests). */
    public static String withOnboardingDefaults(final String createClientJson) {
        final JsonObject body = JsonParser.parseString(createClientJson).getAsJsonObject();
        final boolean person = !body.has("legalFormId") || body.get("legalFormId").getAsLong() == ClientTestData.LEGAL_FORM_PERSON;
        if (person && !body.has("clientIdentifiers")) {
            final JsonArray identifiers = new JsonArray();
            identifiers.add(GSON.toJsonTree(defaultClientIdentifierAsMap()));
            body.add("clientIdentifiers", identifiers);
        }
        if (!body.has("contacts")) {
            body.add("contacts", GSON.toJsonTree(mandatoryContacts()));
        }
        return body.toString();
    }

    /** One contact per active mandatory contact type, each with a fresh value that matches the type's regex. */
    public static List<PostClientsContact> mandatoryContacts() {
        final List<PostClientsContact> contacts = new ArrayList<>();
        for (final ContactTypeData type : mandatoryContactTypes()) {
            contacts.add(new PostClientsContact().contactTypeId(type.getId()).contactValue(contactValueFor(type)).primary(true));
        }
        return contacts;
    }

    private static synchronized List<ContactTypeData> mandatoryContactTypes() {
        if (mandatoryContactTypes == null) {
            mandatoryContactTypes = ok(
                    () -> FineractFeignClientHelper.getFineractFeignClient().create(ContactTypeApi.class).retrieveAllContactTypes())
                    .stream().filter(type -> "ACTIVE".equalsIgnoreCase(type.getStatus()) && Boolean.TRUE.equals(type.getMandatory()))
                    .toList();
        }
        return mandatoryContactTypes;
    }

    private static String contactValueFor(final ContactTypeData type) {
        final String example = type.getExample() == null ? "" : type.getExample();
        final String candidate = example.contains("@")
                ? Utils.uniqueRandomStringGenerator("it", 8).toLowerCase(Locale.ROOT) + "@example.com"
                : "+2567" + Utils.randomNumberGenerator(8);
        final String regex = type.getValidationRegex();
        if (regex == null || regex.isBlank() || Pattern.compile(regex).matcher(candidate).matches()) {
            return candidate;
        }
        if (!example.isEmpty() && Pattern.compile(regex).matcher(example).matches()) {
            return example;
        }
        throw new IllegalStateException("Cannot build a test value for contact type " + type.getTypeCode() + " (regex " + regex + ")");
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
