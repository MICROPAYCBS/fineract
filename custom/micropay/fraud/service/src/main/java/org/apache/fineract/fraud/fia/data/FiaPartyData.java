/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.data;

import java.util.List;

/**
 * The customer as the report describes them: a person or an organisation, with identity documents, addresses and
 * contacts.
 *
 * Dates are ISO strings.
 *
 * @param nationality
 *            the name of the nationality country (COUNTRY code value)
 */
public record FiaPartyData(Long clientId, String accountNo, boolean organisation, String firstName, String middleName, String lastName,
        String fullName, String dateOfBirth, String gender, String nationality, String mobileNo, String email, String officeName,
        String incorporationNumber, String incorporationDate, List<Identifier> identifiers, List<Address> addresses) {

    public record Identifier(String type, String number, String description) {
    }

    public record Address(String type, String line1, String line2, String city, String district, String postalCode, String country) {
    }

    /** The name as one string: the full name of an organisation, or the person's names in order. */
    public String displayName() {
        if (fullName != null && !fullName.isBlank()) {
            return fullName;
        }
        final StringBuilder name = new StringBuilder();
        for (String part : new String[] { firstName, middleName, lastName }) {
            if (part != null && !part.isBlank()) {
                if (!name.isEmpty()) {
                    name.append(' ');
                }
                name.append(part.trim());
            }
        }
        return name.toString();
    }
}
