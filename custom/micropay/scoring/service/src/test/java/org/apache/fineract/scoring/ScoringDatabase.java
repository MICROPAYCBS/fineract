/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchClientAccessReadService;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.scoring.service.ScoringAccess;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** Runs the module's own SQL in memory, for a user of one branch; scoring-schema.sql has the tables. */
public final class ScoringDatabase {

    public static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    public final JdbcTemplate jdbc;
    public final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    public final AppUser user = mock(AppUser.class);
    public final CrossBranchClientAccessReadService crossBranch = mock(CrossBranchClientAccessReadService.class);
    public final ScoringAccess access;

    public ScoringDatabase() {
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("scoring-schema.sql")).execute(source);
        this.jdbc = new JdbcTemplate(source);
        this.access = new ScoringAccess(this.context, this.crossBranch, this.jdbc);
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);
        lenient().when(this.user.getId()).thenReturn(7L);
        userOf(".");
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
    }

    /** The branch of the user who asks from here on. */
    public void userOf(final String hierarchy) {
        lenient().when(this.context.officeHierarchy()).thenReturn(hierarchy);
        doAnswer(call -> {
            if (!call.<String>getArgument(0).startsWith(hierarchy)) {
                throw new NoAuthorizationException("other branch");
            }
            return null;
        }).when(this.context).validateAccessRights(anyString());
    }

    public void client(final long id, final long office) {
        this.jdbc.update("INSERT INTO m_client (id, office_id) VALUES (?, ?)", id, office);
    }

    /** A loan of 1000 on product 5. */
    public void loan(final long id, final Long client, final int status) {
        this.jdbc.update("INSERT INTO m_loan (id, client_id, group_id, product_id, loan_status_id, principal_amount,"
                + " principal_amount_proposed, approved_principal, principal_outstanding_derived, number_of_repayments)"
                + " VALUES (?, ?, ?, 5, ?, 1000, 1000, 900, 600, 4)", id, client, client == null ? 30L : null, status);
    }

    public static JsonCommand command(final String json) {
        final JsonCommand command = mock(JsonCommand.class);
        lenient().when(command.json()).thenReturn(json.replace('\'', '"'));
        lenient().when(command.commandId()).thenReturn(99L);
        return command;
    }

    public static void refuse(final PlatformSecurityContext context, final AppUser user) {
        lenient().when(context.authenticatedUser()).thenReturn(user);
        doThrow(new NoAuthorizationException("no permission")).when(user).validateHasReadPermission(anyString());
    }

    public static void close() {
        ThreadLocalContextUtil.reset();
    }
}
