/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** Runs the module's own SQL in memory, in PostgreSQL mode; organisation-schema.sql has the rows. */
public final class OrganisationDatabase {

    public final JdbcTemplate jdbc;
    public final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    public final AppUser user = mock(AppUser.class);
    public final DatabaseSpecificSQLGenerator sql;
    public final PaginationHelper pages;

    public OrganisationDatabase() {
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE", "sa",
                "");
        new ResourceDatabasePopulator(new ClassPathResource("organisation-schema.sql")).execute(source);
        this.jdbc = new JdbcTemplate(source);
        final DatabaseTypeResolver type = mock(DatabaseTypeResolver.class);
        lenient().when(type.isPostgreSQL()).thenReturn(true);
        this.sql = new DatabaseSpecificSQLGenerator(type, null);
        this.pages = new PaginationHelper(this.sql, type);
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);
        userOf(1L, null, 100L, "ALL_FUNCTIONS");
    }

    /** The user who asks from here on. */
    public void userOf(final long office, final Long staff, final long id, final String... permissions) {
        final Office own = mock(Office.class);
        lenient().when(own.getId()).thenReturn(office);
        lenient().when(own.getHierarchy()).thenReturn(office == 1L ? "." : "." + office + ".");
        lenient().when(this.user.getOffice()).thenReturn(own);
        lenient().when(this.user.getId()).thenReturn(id);
        lenient().when(this.user.getStaffId()).thenReturn(staff);
        final Set<String> given = Set.of(permissions);
        lenient().when(this.user.hasNotPermissionForAnyOf(any(String[].class)))
                .thenAnswer(call -> Stream.of(call.getArguments()).noneMatch(given::contains));
    }
}
