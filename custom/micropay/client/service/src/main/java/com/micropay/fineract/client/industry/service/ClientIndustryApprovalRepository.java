/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.industry.service;

import com.micropay.fineract.client.industry.data.ClientIndustryApprovalData;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Plain JDBC storage of the approvals ({@code m_client_industry_approval}) and the prohibited flags they are about. */
@Repository
@RequiredArgsConstructor
public class ClientIndustryApprovalRepository {

    private final JdbcTemplate jdbcTemplate;

    /** A sub-industry is prohibited by its own flag or by the flag of its industry, as in the customer risk score. */
    record SubIndustry(String name, boolean prohibited) {
    }

    Optional<SubIndustry> findSubIndustry(final Long subIndustryId) {
        return this.jdbcTemplate
                .query("SELECT s.sub_industry_name, s.prohibited_flag, i.prohibited_industry_flag FROM m_sub_industry s "
                        + "LEFT JOIN m_industry i ON i.id = s.industry_id WHERE s.id = ?",
                        (rs, rowNum) -> new SubIndustry(rs.getString("sub_industry_name"),
                                "Y".equals(rs.getString("prohibited_flag")) || "Y".equals(rs.getString("prohibited_industry_flag"))),
                        subIndustryId)
                .stream().findFirst();
    }

    boolean isApproved(final Long clientId, final Long subIndustryId) {
        final Integer count = this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_client_industry_approval WHERE client_id = ? AND sub_industry_id = ?", Integer.class, clientId,
                subIndustryId);
        return count != null && count > 0;
    }

    List<ClientIndustryApprovalData> findByClient(final Long clientId) {
        return this.jdbcTemplate.query(
                "SELECT a.id, a.sub_industry_id, s.sub_industry_name, a.reason, a.approved_by, u.username, a.approved_on_utc "
                        + "FROM m_client_industry_approval a JOIN m_sub_industry s ON s.id = a.sub_industry_id "
                        + "LEFT JOIN m_appuser u ON u.id = a.approved_by WHERE a.client_id = ? ORDER BY a.id DESC",
                (rs, rowNum) -> new ClientIndustryApprovalData(rs.getLong("id"), rs.getLong("sub_industry_id"),
                        rs.getString("sub_industry_name"), rs.getString("reason"), rs.getLong("approved_by"), rs.getString("username"),
                        rs.getObject("approved_on_utc", OffsetDateTime.class)),
                clientId);
    }

    void insert(final Long clientId, final Long subIndustryId, final String reason, final Long userId, final OffsetDateTime now) {
        this.jdbcTemplate
                .update("INSERT INTO m_client_industry_approval (client_id, sub_industry_id, reason, approved_by, approved_on_utc) "
                        + "VALUES (?, ?, ?, ?, ?)", clientId, subIndustryId, reason, userId, now);
    }
}
