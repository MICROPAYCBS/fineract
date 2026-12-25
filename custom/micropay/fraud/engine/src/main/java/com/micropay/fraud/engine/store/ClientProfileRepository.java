/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.store;

import com.micropay.fraud.engine.event.ClientEvent;
import com.micropay.fraud.engine.event.PartyType;
import com.micropay.fraud.engine.watchlist.ScreeningSubject;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * What the engine knows about each client: activation date for the rules, and name, date of birth and party type for
 * watchlist screening.
 */
@Repository
@RequiredArgsConstructor
public class ClientProfileRepository {

    private static final int MAX_NAME = 300;

    private final JdbcTemplate jdbcTemplate;

    /**
     * Stores the client. Fields the event leaves empty keep their stored value.
     */
    public void save(ClientEvent client, Instant at) {
        final Date activation = client.activationDate() == null ? null : Date.valueOf(client.activationDate());
        final Date birth = client.dateOfBirth() == null ? null : Date.valueOf(client.dateOfBirth());
        final String party = client.partyType() == null || client.partyType() == PartyType.UNKNOWN ? null : client.partyType().name();
        final String fullName = client.fullName() == null || client.fullName().length() <= MAX_NAME ? client.fullName()
                : client.fullName().substring(0, MAX_NAME);
        final int updated = jdbcTemplate.update(
                "UPDATE fe_client_profile SET activation_date = COALESCE(?, activation_date), office_id = COALESCE(?, office_id), "
                        + "display_name = COALESCE(?, display_name), full_name = COALESCE(?, full_name), "
                        + "date_of_birth = COALESCE(?, date_of_birth), party_type = COALESCE(?, party_type), updated_at = ? "
                        + "WHERE tenant_id = ? AND client_id = ?",
                activation, client.officeId(), client.displayName(), fullName, birth, party, Timestamp.from(at), client.tenantId(),
                client.clientId());
        if (updated == 0) {
            jdbcTemplate.update(
                    "INSERT INTO fe_client_profile (tenant_id, client_id, activation_date, office_id, display_name, full_name, date_of_birth, "
                            + "party_type, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    client.tenantId(), client.clientId(), activation, client.officeId(), client.displayName(), fullName, birth, party,
                    Timestamp.from(at));
        }
    }

    /**
     * For a client whose date of birth was removed in Fineract, which {@link #save} would keep.
     */
    public void clearDateOfBirth(String tenantId, Long clientId) {
        jdbcTemplate.update("UPDATE fe_client_profile SET date_of_birth = NULL WHERE tenant_id = ? AND client_id = ?", tenantId, clientId);
    }

    public Optional<LocalDate> findActivationDate(String tenantId, Long clientId) {
        return jdbcTemplate.queryForList("SELECT activation_date FROM fe_client_profile WHERE tenant_id = ? AND client_id = ?", Date.class,
                tenantId, clientId).stream().filter(Objects::nonNull).map(Date::toLocalDate).findFirst();
    }

    public Optional<ScreeningSubject> findSubject(String tenantId, Long clientId) {
        return jdbcTemplate.query(
                "SELECT tenant_id, client_id, full_name, date_of_birth, party_type FROM fe_client_profile "
                        + "WHERE tenant_id = ? AND client_id = ? AND full_name IS NOT NULL",
                (rs, rowNum) -> subject(rs), tenantId, clientId).stream().findFirst();
    }

    /** Every tenant with stored clients. */
    public List<String> findTenants() {
        return jdbcTemplate.queryForList("SELECT DISTINCT tenant_id FROM fe_client_profile ORDER BY tenant_id", String.class);
    }

    /**
     * The tenant's next clients, in key order after the given one, not yet screened against {@code version} or changed
     * since their last screening.
     */
    public List<ScreeningSubject> findDueForScreening(String tenantId, String version, Long afterClient, int limit) {
        return jdbcTemplate.query("SELECT tenant_id, client_id, full_name, date_of_birth, party_type FROM fe_client_profile "
                + "WHERE tenant_id = ? AND client_id > ? AND full_name IS NOT NULL AND (screened_version IS NULL OR screened_version <> ? OR updated_at > screened_at) "
                + "ORDER BY client_id LIMIT ?", (rs, rowNum) -> subject(rs), tenantId, afterClient, version, limit);
    }

    public void markScreened(String tenantId, Long clientId, String version, Instant at) {
        jdbcTemplate.update("UPDATE fe_client_profile SET screened_version = ?, screened_at = ? WHERE tenant_id = ? AND client_id = ?",
                version, Timestamp.from(at), tenantId, clientId);
    }

    /**
     * The customer's risk tier in effect, as last reported by Fineract.
     */
    public Optional<String> findRiskTier(String tenantId, Long clientId) {
        return jdbcTemplate.queryForList("SELECT risk_tier FROM fe_client_profile WHERE tenant_id = ? AND client_id = ?", String.class,
                tenantId, clientId).stream().filter(Objects::nonNull).findFirst();
    }

    public void saveRiskTier(String tenantId, Long clientId, String tier, Instant at) {
        final int updated = jdbcTemplate.update(
                "UPDATE fe_client_profile SET risk_tier = ?, risk_tier_at = ? WHERE tenant_id = ? AND client_id = ?", tier,
                Timestamp.from(at), tenantId, clientId);
        if (updated == 0) {
            jdbcTemplate.update(
                    "INSERT INTO fe_client_profile (tenant_id, client_id, updated_at, risk_tier, risk_tier_at) VALUES (?, ?, ?, ?, ?)",
                    tenantId, clientId, Timestamp.from(at), tier, Timestamp.from(at));
        }
    }

    /**
     * Notes that the customer's alerts changed, so their counts are reported to Fineract at the next sync.
     */
    public void markRiskSignalsChanged(String tenantId, Long clientId, Instant at) {
        final int updated = jdbcTemplate.update(
                "UPDATE fe_client_profile SET risk_signals_changed = ? WHERE tenant_id = ? AND client_id = ?", true, tenantId, clientId);
        if (updated == 0) {
            jdbcTemplate.update(
                    "INSERT INTO fe_client_profile (tenant_id, client_id, updated_at, risk_signals_changed) VALUES (?, ?, ?, ?)", tenantId,
                    clientId, Timestamp.from(at), true);
        }
    }

    public record ClientKey(String tenantId, Long clientId) {
    }

    /** The next marked customers, in key order after the given one. */
    public List<ClientKey> findRiskSignalsChanged(ClientKey after, int limit) {
        return jdbcTemplate.query(
                "SELECT tenant_id, client_id FROM fe_client_profile WHERE risk_signals_changed = ? "
                        + "AND (tenant_id > ? OR (tenant_id = ? AND client_id > ?)) ORDER BY tenant_id, client_id LIMIT ?",
                (rs, rowNum) -> new ClientKey(rs.getString("tenant_id"), rs.getLong("client_id")), true, after.tenantId(), after.tenantId(),
                after.clientId(), limit);
    }

    public void clearRiskSignalsChanged(String tenantId, Long clientId) {
        jdbcTemplate.update("UPDATE fe_client_profile SET risk_signals_changed = ? WHERE tenant_id = ? AND client_id = ?", false, tenantId,
                clientId);
    }

    private static ScreeningSubject subject(ResultSet rs) throws SQLException {
        final Date birth = rs.getDate("date_of_birth");
        final String party = rs.getString("party_type");
        return new ScreeningSubject(rs.getString("tenant_id"), rs.getLong("client_id"), rs.getString("full_name"),
                birth == null ? null : birth.toLocalDate(), party == null ? PartyType.UNKNOWN : PartyType.valueOf(party));
    }
}
