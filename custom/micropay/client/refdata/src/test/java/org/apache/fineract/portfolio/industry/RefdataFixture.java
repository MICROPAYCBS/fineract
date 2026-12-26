/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.industry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** The module's own SQL in memory; refdata-schema.sql has the rows. In JSON here ' stands for ". */
public final class RefdataFixture {

    public static final java.time.LocalDate TODAY = java.time.LocalDate.of(2026, 12, 15);

    public final JdbcTemplate jdbc;
    public final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    public final AppUser user = mock(AppUser.class);
    public final FromJsonHelper json = new FromJsonHelper();

    public RefdataFixture() {
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("refdata-schema.sql")).execute(source);
        this.jdbc = new JdbcTemplate(source);
        lenient().when(this.context.authenticatedUser()).thenReturn(this.user);
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
    }

    public static void close() {
        ThreadLocalContextUtil.reset();
    }

    public static JsonCommand command(final String text) {
        final String json = text.replace('\'', '"');
        final JsonCommand command = mock(JsonCommand.class);
        lenient().when(command.json()).thenReturn(json);
        lenient().when(command.parsedJson()).thenReturn(JsonParser.parseString(json));
        lenient().when(command.entityId()).thenReturn(5L);
        return command;
    }

    public void allNeedReadPermission(final List<Supplier<Object>> reads) {
        doThrow(new NoAuthorizationException("no permission")).when(this.user).validateHasReadPermission(anyString());
        for (Supplier<Object> read : reads) {
            assertThrows(NoAuthorizationException.class, read::get);
        }
    }

    /** The parameters that are refused, each once. */
    public static List<String> refused(final Runnable request) {
        final PlatformApiDataValidationException refusal = assertThrows(PlatformApiDataValidationException.class, request::run);
        assertThat(refusal.getErrors()).isNotEmpty();
        return refusal.getErrors().stream().map(ApiParameterError::getParameterName).distinct().toList();
    }
}
