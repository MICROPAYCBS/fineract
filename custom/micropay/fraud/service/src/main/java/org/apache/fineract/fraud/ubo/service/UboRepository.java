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
package org.apache.fineract.fraud.ubo.service;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.ubo.data.UboData;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Plain JDBC storage for beneficial owners ({@code m_client_ubo}, from the Micropay platform schema).
 */
@Repository
@RequiredArgsConstructor
public class UboRepository {

    private static final String SELECT = "SELECT u.*, it.code_value AS identification_type_name, nc.code_value AS nationality_name, "
            + "cu.username AS created_by_username, mu.username AS modified_by_username FROM m_client_ubo u "
            + "LEFT JOIN m_code_value it ON it.id = u.identification_type_id LEFT JOIN m_code_value nc ON nc.id = u.nationality_country_id "
            + "LEFT JOIN m_appuser cu ON cu.id = u.created_by LEFT JOIN m_appuser mu ON mu.id = u.last_modified_by";
    private static final RowMapper<UboData> MAPPER = UboRepository::map;

    private final JdbcTemplate jdbcTemplate;

    public List<UboData> findByClient(Long clientId) {
        return jdbcTemplate.query(SELECT + " WHERE u.client_id = ? ORDER BY CASE WHEN u.status = 'ACTIVE' THEN 0 ELSE 1 END, "
                + "u.ownership_percentage DESC, u.id", MAPPER, clientId);
    }

    public Optional<UboData> findById(Long uboId) {
        return jdbcTemplate.query(SELECT + " WHERE u.id = ?", MAPPER, uboId).stream().findFirst();
    }

    /** Total ownership of the client's active owners, leaving one out (null to count all). */
    public BigDecimal totalActiveOwnership(Long clientId, Long excludedUboId) {
        final BigDecimal total = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(ownership_percentage), 0) FROM m_client_ubo WHERE client_id = ? AND status = ? AND id <> ?",
                BigDecimal.class, clientId, UboData.ACTIVE, excludedUboId == null ? -1L : excludedUboId);
        return total == null ? BigDecimal.ZERO : total;
    }

    public Long insert(UboValues values, Long clientId, Long userId, OffsetDateTime now) {
        final KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            final PreparedStatement ps = con.prepareStatement("INSERT INTO m_client_ubo (client_id, ubo_name, ownership_percentage, "
                    + "identification_type_id, identification_number, nationality_country_id, pep_flag, status, created_by, created_on_utc, "
                    + "last_modified_by, last_modified_on_utc, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)",
                    new String[] { "id" });
            ps.setLong(1, clientId);
            ps.setString(2, values.uboName());
            ps.setBigDecimal(3, values.ownershipPercentage());
            ps.setObject(4, values.identificationTypeId() == null ? null : values.identificationTypeId().intValue(),
                    java.sql.Types.INTEGER);
            ps.setString(5, values.identificationNumber());
            ps.setObject(6, values.nationalityCountryId() == null ? null : values.nationalityCountryId().intValue(),
                    java.sql.Types.INTEGER);
            ps.setString(7, values.pep() ? "Y" : "N");
            ps.setString(8, UboData.ACTIVE);
            ps.setLong(9, userId);
            ps.setObject(10, now);
            ps.setLong(11, userId);
            ps.setObject(12, now);
            return ps;
        }, keyHolder);
        return Objects.requireNonNull(keyHolder.getKey()).longValue();
    }

    public void update(Long uboId, UboValues values, Long userId, OffsetDateTime now) {
        jdbcTemplate.update("UPDATE m_client_ubo SET ubo_name = ?, ownership_percentage = ?, identification_type_id = ?, "
                + "identification_number = ?, nationality_country_id = ?, pep_flag = ?, last_modified_by = ?, last_modified_on_utc = ?, "
                + "version = version + 1 WHERE id = ?", values.uboName(), values.ownershipPercentage(),
                toInt(values.identificationTypeId()), values.identificationNumber(), toInt(values.nationalityCountryId()),
                values.pep() ? "Y" : "N", userId, now, uboId);
    }

    public void deactivate(Long uboId, Long userId, OffsetDateTime now) {
        jdbcTemplate.update("UPDATE m_client_ubo SET status = ?, last_modified_by = ?, last_modified_on_utc = ?, version = version + 1 "
                + "WHERE id = ?", UboData.INACTIVE, userId, now, uboId);
    }

    /** Legal form of the client (1 person, 2 organisation), empty when the client does not exist. */
    public Optional<Integer> findClientLegalForm(Long clientId) {
        final List<Integer> forms = jdbcTemplate.query("SELECT legal_form_enum FROM m_client WHERE id = ?",
                (rs, rowNum) -> rs.getObject("legal_form_enum", Integer.class), clientId);
        if (forms.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(forms.get(0) == null ? 0 : forms.get(0));
    }

    public boolean isCodeValueOf(Long codeValueId, String codeName) {
        final Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_code_value cv JOIN m_code c ON c.id = cv.code_id " + "WHERE cv.id = ? AND c.code_name = ?",
                Integer.class, codeValueId, codeName);
        return count != null && count > 0;
    }

    private static Integer toInt(Long value) {
        return value == null ? null : value.intValue();
    }

    private static UboData map(ResultSet rs, int rowNum) throws SQLException {
        final OffsetDateTime createdOn = rs.getObject("created_on_utc", OffsetDateTime.class);
        final OffsetDateTime modifiedOn = rs.getObject("last_modified_on_utc", OffsetDateTime.class);
        return new UboData(rs.getLong("id"), rs.getLong("client_id"), rs.getString("ubo_name"), rs.getBigDecimal("ownership_percentage"),
                longOrNull(rs, "identification_type_id"), rs.getString("identification_type_name"), rs.getString("identification_number"),
                longOrNull(rs, "nationality_country_id"), rs.getString("nationality_name"), "Y".equalsIgnoreCase(rs.getString("pep_flag")),
                rs.getString("status"), rs.getString("created_by_username"), createdOn == null ? null : createdOn.toString(),
                rs.getString("modified_by_username"), modifiedOn == null ? null : modifiedOn.toString());
    }

    /**
     * A nullable number column as Long, whatever its integer width (int4 columns refuse getObject(..., Long.class)).
     */
    private static Long longOrNull(ResultSet rs, String column) throws SQLException {
        final long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }
}
