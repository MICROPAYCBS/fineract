/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.micropay.fineract.privacy.mask.PrivacyItem;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.domain.CommandSourceRepository;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.KeyHolder;

/** Revealing one client's personal data for a while, and what the user is told they may see. */
@ExtendWith(MockitoExtension.class)
class PrivacyRevealServiceTest {

    private static final long CLIENT_ID = 21L;
    private static final long USER_ID = 7L;
    private static final int REVEAL_MINUTES = 20;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PrivacyAccessService accessService;
    @Mock
    private PrivacyAccessLogService accessLog;
    @Mock
    private AppUser user;
    @Mock
    private CommandSourceRepository commandSources;

    private PrivacyRevealService service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        final PrivacySettings settings = new PrivacySettings(true, REVEAL_MINUTES, 15, "", ".*", "", "", 10);
        this.service = new PrivacyRevealService(this.context, this.jdbcTemplate, new FromJsonHelper(), settings, this.accessService,
                this.accessLog, this.commandSources);
        lenient().when(this.user.getId()).thenReturn(USER_ID);
        when(this.context.authenticatedUser()).thenReturn(this.user);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private void permissions(final String... held) {
        final Set<String> codes = Set.of(held);
        when(this.user.hasNotPermissionForAnyOf(any(String[].class)))
                .thenAnswer(call -> Arrays.stream(call.getArguments()).noneMatch(codes::contains));
    }

    private void assertNothingRevealed() {
        verify(this.jdbcTemplate, never()).update(any(PreparedStatementCreator.class), any(KeyHolder.class));
        verifyNoInteractions(this.accessLog);
    }

    @Test
    void aRevealIsGrantedForTheConfiguredMinutesAndLoggedWithItsReason() throws SQLException {
        final Connection connection = mock(Connection.class);
        final PreparedStatement insert = mock(PreparedStatement.class);
        when(connection.prepareStatement(contains("INSERT INTO m_privacy_reveal_grant"), any(String[].class))).thenReturn(insert);
        doAnswer(call -> {
            call.getArgument(0, PreparedStatementCreator.class).createPreparedStatement(connection);
            call.getArgument(1, KeyHolder.class).getKeyList().add(new HashMap<>(Map.of("id", 55L)));
            return 1;
        }).when(this.jdbcTemplate).update(any(PreparedStatementCreator.class), any(KeyHolder.class));

        final CommandProcessingResult result = this.service.reveal(CLIENT_ID, JsonCommand.from("{\"reason\":\" Customer at the desk \"}"));

        verify(this.accessService).requireClientInScope(this.user, CLIENT_ID);
        final ArgumentCaptor<Timestamp> granted = ArgumentCaptor.captor();
        final ArgumentCaptor<Timestamp> expires = ArgumentCaptor.captor();
        verify(insert).setLong(1, USER_ID);
        verify(insert).setLong(2, CLIENT_ID);
        verify(insert).setString(3, "Customer at the desk");
        verify(insert).setTimestamp(eq(4), granted.capture());
        verify(insert).setTimestamp(eq(5), expires.capture());
        assertThat(Duration.between(granted.getValue().toLocalDateTime(), expires.getValue().toLocalDateTime()))
                .isEqualTo(Duration.ofMinutes(REVEAL_MINUTES));
        verify(this.accessLog).record(USER_ID, CLIENT_ID, PrivacyItem.REVEAL, "Customer at the desk", false, null, null);
        assertThat(result.getResourceId()).isEqualTo(55L);
        assertThat(result.getChanges()).containsEntry("revealMinutes", REVEAL_MINUTES).containsEntry("revealedUntil",
                PrivacyRevealService.iso(expires.getValue().toLocalDateTime()));
    }

    /** The signed-in user approves command 900, which the maker submitted. */
    private JsonCommand approvedCommandOf(final AppUser maker) {
        final CommandSource submitted = mock(CommandSource.class);
        when(submitted.getMaker()).thenReturn(maker);
        when(this.commandSources.findById(900L)).thenReturn(Optional.of(submitted));
        final FromJsonHelper helper = new FromJsonHelper();
        final String json = "{\"reason\":\"Customer at the desk\"}";
        return JsonCommand.fromExistingCommand(900L, json, helper.parse(json), helper, "CLIENTPII", CLIENT_ID, null, null, CLIENT_ID, null,
                null, null, null);
    }

    @Test
    void anApprovedRevealGoesToTheUserWhoAskedForIt() throws SQLException {
        final long makerId = 8L;
        final AppUser maker = mock(AppUser.class);
        when(maker.getId()).thenReturn(makerId);
        final PreparedStatement insert = mock(PreparedStatement.class);
        final Connection connection = mock(Connection.class);
        when(connection.prepareStatement(contains("INSERT INTO m_privacy_reveal_grant"), any(String[].class))).thenReturn(insert);
        doAnswer(call -> {
            call.getArgument(0, PreparedStatementCreator.class).createPreparedStatement(connection);
            return 1;
        }).when(this.jdbcTemplate).update(any(PreparedStatementCreator.class), any(KeyHolder.class));

        this.service.reveal(CLIENT_ID, approvedCommandOf(maker));

        verify(insert).setLong(1, makerId);
        verify(this.accessLog).record(makerId, CLIENT_ID, PrivacyItem.REVEAL, "Customer at the desk", false, null, null);
        verify(this.accessService).requireClientInScope(this.user, CLIENT_ID);
        verify(this.accessService).requireClientInScope(maker, CLIENT_ID);
    }

    @Test
    void anApprovalIsRefusedWhenTheClientLeftTheRequestersOffices() {
        final AppUser maker = mock(AppUser.class);
        when(maker.getId()).thenReturn(8L);
        final JsonCommand command = approvedCommandOf(maker);
        lenient().doThrow(new ClientNotFoundException(CLIENT_ID)).when(this.accessService).requireClientInScope(maker, CLIENT_ID);

        assertThrows(ClientNotFoundException.class, () -> this.service.reveal(CLIENT_ID, command));
        assertNothingRevealed();
    }

    @Test
    void aRevealNeedsAReason() {
        for (String json : new String[] { null, "{}", "{\"reason\":\"  \"}", "{\"reason\":\"" + "x".repeat(501) + "\"}" }) {
            assertThrows(PlatformApiDataValidationException.class, () -> this.service.reveal(CLIENT_ID, JsonCommand.from(json)));
        }
        assertNothingRevealed();
    }

    @Test
    void theLengthOfARevealCannotBeChosen() {
        assertThrows(UnsupportedParameterException.class,
                () -> this.service.reveal(CLIENT_ID, JsonCommand.from("{\"reason\":\"Call\",\"revealMinutes\":9999}")));
        assertNothingRevealed();
    }

    @Test
    void aClientOutsideTheUsersOfficeIsNotRevealed() {
        doThrow(new ClientNotFoundException(CLIENT_ID)).when(this.accessService).requireClientInScope(this.user, CLIENT_ID);

        assertThrows(ClientNotFoundException.class,
                () -> this.service.reveal(CLIENT_ID, JsonCommand.from("{\"reason\":\"Customer at the desk\"}")));
        assertNothingRevealed();
    }

    @Test
    void theStatusOfAUserWhoSeesEveryoneHasNoEnd() {
        permissions("ALL_FUNCTIONS");
        when(this.accessService.seesAllPersonalData(this.user)).thenReturn(true);

        assertThat(this.service.status(CLIENT_ID)).containsEntry("piiVisible", true).containsEntry("seesAll", true)
                .containsEntry("canReveal", true).containsEntry("revealedUntil", null);

        verify(this.user).validateHasReadPermission("CLIENT");
        verify(this.accessService).requireClientInScope(this.user, CLIENT_ID);
    }

    @Test
    void theStatusFollowsTheUsersReveal() {
        permissions("REVEAL_CLIENTPII");
        when(this.accessService.revealedUntil(USER_ID, CLIENT_ID)).thenReturn(LocalDateTime.of(2026, 12, 23, 10, 5), (LocalDateTime) null);

        assertThat(this.service.status(CLIENT_ID)).containsEntry("piiVisible", true).containsEntry("seesAll", false)
                .containsEntry("canReveal", true).containsEntry("revealedUntil", "2026-12-23T10:05:00Z");
        assertThat(this.service.status(CLIENT_ID)).containsEntry("piiVisible", false).containsEntry("revealedUntil", null);
    }

    @Test
    void aUserWithoutThePermissionCannotReveal() {
        permissions("READ_CLIENT");

        assertThat(this.service.status(CLIENT_ID)).containsEntry("piiVisible", false).containsEntry("canReveal", false);
    }
}
