/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.util.List;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class TreasuryActorTest {

    private static final long CHECKER = 13L;
    private static final long MAKER = 16L;

    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final TreasuryActor actor = new TreasuryActor(this.context, this.jdbcTemplate);

    @BeforeEach
    void setUp() {
        final AppUser checker = mock(AppUser.class);
        when(checker.getId()).thenReturn(CHECKER);
        when(this.context.authenticatedUser()).thenReturn(checker);
    }

    @Test
    void approvedMakerCheckerCommandBelongsToItsMaker() {
        when(this.jdbcTemplate.queryForList(anyString(), eq(Long.class), eq(1738L))).thenReturn(List.of(MAKER));

        assertEquals(MAKER, this.actor.userId(existingCommand(1738L)));
    }

    @Test
    void directCommandBelongsToTheCurrentUser() {
        assertEquals(CHECKER, this.actor.userId(JsonCommand.from("{}")));
        verify(this.jdbcTemplate, never()).queryForList(anyString(), eq(Long.class), eq(1738L));
    }

    @Test
    void unknownCommandFallsBackToTheCurrentUser() {
        when(this.jdbcTemplate.queryForList(anyString(), eq(Long.class), eq(99L))).thenReturn(List.of());

        assertEquals(CHECKER, this.actor.userId(existingCommand(99L)));
    }

    private static JsonCommand existingCommand(final Long commandId) {
        return JsonCommand.fromExistingCommand(commandId, "{}", JsonParser.parseString("{}"), new FromJsonHelper(), "TREASURYTRANSFER",
                null, null, null, null, null, null, null, null);
    }
}
