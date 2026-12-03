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
package org.apache.fineract.fraud.blacklist.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.EnumSet;
import org.apache.fineract.fraud.blacklist.data.BlacklistEntryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistFlag;
import org.apache.fineract.fraud.blacklist.data.BlacklistSourceType;
import org.apache.fineract.fraud.blacklist.data.BlacklistStatus;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BlacklistDataValidatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);

    @Mock
    private BlacklistRepository repository;

    private BlacklistDataValidator underTest;

    @BeforeEach
    void setUp() {
        underTest = new BlacklistDataValidator(new FromJsonHelper(), repository);
    }

    @Test
    void createDefaultsToManualStartingTodayAndKeepsChosenBlocks() {
        when(repository.isBlacklistReason(4L)).thenReturn(true);

        final BlacklistEntryValues values = underTest.validateEntry("{\"reasonId\": 4, \"blockWithdrawals\": true, \"pep\": true}", null,
                TODAY);

        assertEquals(BlacklistSourceType.MANUAL, values.sourceType());
        assertEquals(TODAY, values.startDate());
        assertNull(values.endDate());
        assertEquals(EnumSet.of(BlacklistFlag.BLOCK_WITHDRAWALS, BlacklistFlag.PEP), values.flags());
    }

    @Test
    void watchlistAndFraudAlertSourcesSetTheirTags() {
        when(repository.isBlacklistReason(4L)).thenReturn(true);

        final BlacklistEntryValues watchlist = underTest.validateEntry("{\"reasonId\": 4, \"sourceType\": \"WATCHLIST\"}", null, TODAY);
        final BlacklistEntryValues alert = underTest.validateEntry("{\"reasonId\": 4, \"sourceType\": \"FRAUD_ALERT\", \"fraud\": false}",
                null, TODAY);

        assertTrue(watchlist.flags().contains(BlacklistFlag.SANCTIONS_MATCH));
        assertTrue(alert.flags().contains(BlacklistFlag.FRAUD));
    }

    @Test
    void reasonMustBeABlacklistReason() {
        when(repository.isBlacklistReason(9L)).thenReturn(false);

        assertThrows(PlatformApiDataValidationException.class, () -> underTest.validateEntry("{\"reasonId\": 9}", null, TODAY));
        assertThrows(PlatformApiDataValidationException.class, () -> underTest.validateEntry("{\"blockDeposits\": true}", null, TODAY));
    }

    @Test
    void endDateCannotPrecedeStartDate() {
        when(repository.isBlacklistReason(4L)).thenReturn(true);

        assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.validateEntry("{\"reasonId\": 4, \"startDate\": \"2026-12-10\", \"endDate\": \"2026-12-01\", "
                        + "\"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}", null, TODAY));
    }

    @Test
    void updateChangesOnlyTheFieldsSent() {
        final BlacklistEntryData current = BlacklistEntryData.builder().id(1L).clientId(3L).reasonId(4L).categoryId(2L)
                .sourceType(BlacklistSourceType.MANUAL).startDate("2026-11-01").reviewDate("2026-12-01").status(BlacklistStatus.ACTIVE)
                .blockAccountOpening(true).blockWithdrawals(true).comments("Keep").build();

        final BlacklistEntryValues values = underTest.validateEntry(
                "{\"blockWithdrawals\": false, \"blockDeposits\": true, \"reviewDate\": \"2027-06-01\", \"dateFormat\": \"yyyy-MM-dd\", "
                        + "\"locale\": \"en\"}",
                current, TODAY);

        assertEquals(4L, values.reasonId());
        assertEquals(2L, values.categoryId());
        assertEquals("Keep", values.comments());
        assertEquals(LocalDate.of(2026, 11, 1), values.startDate());
        assertEquals(LocalDate.of(2027, 6, 1), values.reviewDate());
        assertEquals(EnumSet.of(BlacklistFlag.BLOCK_ACCOUNT_OPENING, BlacklistFlag.BLOCK_DEPOSITS), values.flags());
        assertEquals(BlacklistStatus.ACTIVE, BlacklistWriteService.statusFor(values, TODAY));
    }

    @Test
    void reviewDateThatHasArrivedMeansPendingReview() {
        final BlacklistEntryValues values = new BlacklistEntryValues(4L, null, null, BlacklistSourceType.MANUAL, null, TODAY, null, TODAY,
                EnumSet.noneOf(BlacklistFlag.class), null);
        assertEquals(BlacklistStatus.PENDING_REVIEW, BlacklistWriteService.statusFor(values, TODAY));
    }

    @Test
    void inForceRespectsStatusAndDates() {
        assertTrue(BlacklistEntryData.isInForce(BlacklistStatus.PENDING_REVIEW, TODAY, TODAY, TODAY));
        assertEquals(false, BlacklistEntryData.isInForce(BlacklistStatus.ACTIVE, TODAY.plusDays(1), null, TODAY));
        assertEquals(false, BlacklistEntryData.isInForce(BlacklistStatus.ACTIVE, TODAY.minusDays(9), TODAY.minusDays(1), TODAY));
        assertEquals(false, BlacklistEntryData.isInForce(BlacklistStatus.REMOVED, TODAY.minusDays(9), null, TODAY));
    }
}
