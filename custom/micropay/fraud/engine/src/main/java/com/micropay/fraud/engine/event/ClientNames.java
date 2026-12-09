/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.event;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Builds a client's screening name and party type the same way from Kafka events and from Fineract's client API.
 */
public final class ClientNames {

    /** Fineract's legal form ids (LegalForm enum). */
    static final long LEGAL_FORM_PERSON = 1L;
    static final long LEGAL_FORM_ENTITY = 2L;

    private ClientNames() {}

    public static String fullName(String firstname, String middlename, String lastname, String fullname, String displayName) {
        final String person = Stream.of(firstname, middlename, lastname).filter(Objects::nonNull).map(String::trim)
                .filter(s -> !s.isEmpty()).collect(Collectors.joining(" "));
        if (!person.isEmpty()) {
            return person;
        }
        if (fullname != null && !fullname.isBlank()) {
            return fullname.trim();
        }
        return displayName == null || displayName.isBlank() ? null : displayName.trim();
    }

    public static PartyType partyType(Long legalFormId) {
        if (legalFormId == null) {
            return PartyType.UNKNOWN;
        }
        if (legalFormId == LEGAL_FORM_PERSON) {
            return PartyType.PERSON;
        }
        return legalFormId == LEGAL_FORM_ENTITY ? PartyType.ENTITY : PartyType.UNKNOWN;
    }
}
