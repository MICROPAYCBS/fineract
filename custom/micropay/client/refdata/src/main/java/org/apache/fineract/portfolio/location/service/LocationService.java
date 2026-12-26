/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.location.service;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.gson.Gson;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** The places of Uganda in m_location, from region to village, and the village of an address. */
@Service
@RequiredArgsConstructor
public class LocationService {

    private static final String VILLAGES = "SELECT r.name, d.name, c.name, s.name, p.name, v.name FROM m_location v"
            + " JOIN m_location p ON p.code = v.parent_code JOIN m_location s ON s.code = p.parent_code"
            + " JOIN m_location c ON c.code = s.parent_code JOIN m_location d ON d.code = c.parent_code"
            + " JOIN m_location r ON r.code = d.parent_code WHERE v.location_type = 'VILLAGE' ORDER BY v.code";

    // The same rule as changeset 3118-fill-address-location-code. MIN picks one place where MySQL, which compares
    // without case, finds two.
    private static final String SET_ADDRESS_CODE = "UPDATE m_address SET location_code = (SELECT MIN(v.code) FROM m_location v"
            + " JOIN m_location p ON p.code = v.parent_code JOIN m_location s ON s.code = p.parent_code"
            + " JOIN m_location c ON c.code = s.parent_code JOIN m_location d ON d.code = c.parent_code"
            + " JOIN m_location r ON r.code = d.parent_code JOIN m_code_value st ON st.code_value = r.name"
            + " WHERE v.name = m_address.town_village AND p.name = m_address.address_line_2 AND s.name = m_address.address_line_1"
            + " AND c.name = m_address.county_district AND d.name = m_address.city AND st.id = m_address.state_province_id) WHERE id = ?";

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;

    // The places change only with a release or a correction in the database, which shows within the hour.
    private final Cache<String, String> treeByTenant = CacheBuilder.newBuilder().expireAfterWrite(Duration.ofHours(1)).build();

    /**
     * Every place as JSON: region, district, county, sub-county and parish as nested keys, with the villages as an
     * array.
     */
    public String retrieveTree() {
        this.context.authenticatedUser();
        final String tenant = ThreadLocalContextUtil.getTenant().getTenantIdentifier();
        String tree = this.treeByTenant.getIfPresent(tenant);
        if (tree == null) {
            tree = readTree();
            this.treeByTenant.put(tenant, tree);
        }
        return tree;
    }

    /**
     * Saves with an address the code of the village that its names stand for, or no code when they are not a known
     * place. The address must have been flushed.
     */
    public void saveCodeOfAddress(final Long addressId) {
        this.jdbcTemplate.update(SET_ADDRESS_CODE, addressId);
    }

    private String readTree() {
        final Map<String, Map<String, Map<String, Map<String, Map<String, List<String>>>>>> regions = new TreeMap<>();
        this.jdbcTemplate.query(VILLAGES, rs -> {
            regions.computeIfAbsent(rs.getString(1), k -> new TreeMap<>()).computeIfAbsent(rs.getString(2), k -> new TreeMap<>())
                    .computeIfAbsent(rs.getString(3), k -> new TreeMap<>()).computeIfAbsent(rs.getString(4), k -> new TreeMap<>())
                    .computeIfAbsent(rs.getString(5), k -> new ArrayList<>()).add(rs.getString(6));
        });
        return new Gson().toJson(regions);
    }
}
