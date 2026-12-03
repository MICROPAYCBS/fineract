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
package org.apache.fineract.fraud.fia.service;

import java.sql.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.fia.data.FiaPartyData;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Reads a customer's details as a report describes them: names, birth or incorporation, nationality, contacts, active
 * identity documents and active addresses.
 */
@Component
@RequiredArgsConstructor
public class FiaPartyReader {

    /** Fineract's legal form of an organisation (non-person). */
    private static final int LEGAL_FORM_ENTITY = 2;

    private final JdbcTemplate jdbcTemplate;

    public Optional<FiaPartyData> read(Long clientId) {
        final List<Map<String, Object>> clients = jdbcTemplate.queryForList("SELECT c.id, c.account_no, c.legal_form_enum, c.firstname, "
                + "c.middlename, c.lastname, c.fullname, c.display_name, c.date_of_birth, CASE c.gender_enum WHEN 1 THEN 'Male' WHEN 2 THEN 'Female' ELSE NULL END AS gender, "
                + "n.code_value AS nationality, " + "c.mobile_no, c.email_address, o.name AS office_name, np.incorp_no FROM m_client c "
                + "LEFT JOIN m_code_value n ON n.id = c.nationality_country_id "
                + "LEFT JOIN m_office o ON o.id = c.office_id LEFT JOIN m_client_non_person np ON np.client_id = c.id WHERE c.id = ?",
                clientId);
        if (clients.isEmpty()) {
            return Optional.empty();
        }
        final Map<String, Object> c = clients.get(0);
        final boolean organisation = c.get("legal_form_enum") instanceof Number n && n.intValue() == LEGAL_FORM_ENTITY;
        final String born = c.get("date_of_birth") instanceof Date d ? d.toLocalDate().toString()
                : c.get("date_of_birth") == null ? null : c.get("date_of_birth").toString();

        final List<FiaPartyData.Identifier> identifiers = jdbcTemplate.query("SELECT v.code_value AS document_type, i.document_key, "
                + "i.description, i.active, i.status FROM m_client_identifier i LEFT JOIN m_code_value v ON v.id = i.document_type_id "
                + "WHERE i.client_id = ? ORDER BY i.id", (rs, n) -> {
                    final Object active = rs.getObject("active");
                    if (active != null && !FiaTransactionReader.yes(active)) {
                        return null;
                    }
                    return new FiaPartyData.Identifier(rs.getString("document_type"), rs.getString("document_key"),
                            rs.getString("description"));
                }, clientId).stream().filter(java.util.Objects::nonNull).toList();

        final List<FiaPartyData.Address> addresses = jdbcTemplate.query("SELECT t.code_value AS address_type, a.street, a.address_line_1, "
                + "a.address_line_2, a.town_village, a.city, a.county_district, a.postal_code, cv.code_value AS country, ca.is_active "
                + "FROM m_client_address ca JOIN m_address a ON a.id = ca.address_id LEFT JOIN m_code_value t ON t.id = ca.address_type_id "
                + "LEFT JOIN m_code_value cv ON cv.id = a.country_id WHERE ca.client_id = ? ORDER BY ca.id", (rs, n) -> {
                    if (!FiaTransactionReader.yes(rs.getObject("is_active"))) {
                        return null;
                    }
                    final String line1 = firstNonBlank(rs.getString("address_line_1"), rs.getString("street"));
                    return new FiaPartyData.Address(rs.getString("address_type"), line1, rs.getString("address_line_2"),
                            firstNonBlank(rs.getString("city"), rs.getString("town_village")), rs.getString("county_district"),
                            rs.getString("postal_code"), rs.getString("country"));
                }, clientId).stream().filter(java.util.Objects::nonNull).toList();

        return Optional.of(new FiaPartyData(clientId, (String) c.get("account_no"), organisation, (String) c.get("firstname"),
                (String) c.get("middlename"), (String) c.get("lastname"),
                organisation ? firstNonBlank((String) c.get("fullname"), (String) c.get("display_name")) : null, organisation ? null : born,
                (String) c.get("gender"), (String) c.get("nationality"), (String) c.get("mobile_no"), (String) c.get("email_address"),
                (String) c.get("office_name"), (String) c.get("incorp_no"), organisation ? born : null, identifiers, addresses));
    }

    private static String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }
}
