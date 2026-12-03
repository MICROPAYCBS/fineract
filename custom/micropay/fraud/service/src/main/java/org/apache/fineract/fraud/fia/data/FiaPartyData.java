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
