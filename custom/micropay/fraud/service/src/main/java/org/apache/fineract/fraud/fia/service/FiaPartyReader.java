/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.service;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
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
                + "a.address_line_2, a.address_line_3, a.town_village, a.city, a.county_district, a.state_province_id, a.postal_code, cv.code_value AS country, ca.is_active "
                + "FROM m_client_address ca JOIN m_address a ON a.id = ca.address_id LEFT JOIN m_code_value t ON t.id = ca.address_type_id "
                + "LEFT JOIN m_code_value cv ON cv.id = a.country_id WHERE ca.client_id = ? ORDER BY ca.id", (rs, n) -> {
                    if (!FiaTransactionReader.yes(rs.getObject("is_active"))) {
                        return null;
                    }
                    return address(rs);
                }, clientId).stream().filter(java.util.Objects::nonNull).toList();

        return Optional.of(new FiaPartyData(clientId, (String) c.get("account_no"), organisation, (String) c.get("firstname"),
                (String) c.get("middlename"), (String) c.get("lastname"),
                organisation ? firstNonBlank((String) c.get("fullname"), (String) c.get("display_name")) : null, organisation ? null : born,
                (String) c.get("gender"), (String) c.get("nationality"), (String) c.get("mobile_no"), (String) c.get("email_address"),
                (String) c.get("office_name"), (String) c.get("incorp_no"), organisation ? born : null, identifiers, addresses));
    }

    /**
     * The address picker of the staff app keeps its six levels in these columns: region in state_province_id, district
     * in city, county in county_district, sub-county in address_line_1, parish in address_line_2 and village in
     * town_village. An address with all six comes from the picker; any other was typed or imported, and its columns
     * mean what they say.
     */
    private static FiaPartyData.Address address(ResultSet rs) throws SQLException {
        final String type = rs.getString("address_type");
        final String street = rs.getString("street");
        final String line1 = rs.getString("address_line_1");
        final String line2 = rs.getString("address_line_2");
        final String village = rs.getString("town_village");
        final String city = rs.getString("city");
        final String county = rs.getString("county_district");
        final String postalCode = rs.getString("postal_code");
        final String country = rs.getString("country");
        if (rs.getObject("state_province_id") != null && StringUtils.isNoneBlank(line1, line2, village, city, county)) {
            return new FiaPartyData.Address(type, joined(street, rs.getString("address_line_3")), joined(village, line2, county), line1,
                    city, postalCode, country);
        }
        return new FiaPartyData.Address(type, firstNonBlank(line1, street), line2, firstNonBlank(city, village), county, postalCode,
                country);
    }

    private static String joined(String... parts) {
        return StringUtils.trimToNull(
                Stream.of(parts).filter(StringUtils::isNotBlank).map(String::trim).distinct().collect(Collectors.joining(", ")));
    }

    private static String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }
}
