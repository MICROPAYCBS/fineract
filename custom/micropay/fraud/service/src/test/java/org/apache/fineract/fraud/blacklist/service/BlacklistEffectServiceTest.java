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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.fraud.blacklist.data.BlacklistEffectData;
import org.apache.fineract.fraud.blacklist.data.BlacklistEffectType;
import org.apache.fineract.fraud.blacklist.data.BlacklistEntryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistSourceType;
import org.apache.fineract.fraud.blacklist.data.BlacklistStatus;
import org.apache.fineract.fraud.hold.data.FraudHoldEffectType;
import org.apache.fineract.fraud.hold.service.FraudHoldRepository;
import org.apache.fineract.fraud.hold.service.FraudHoldTargetRepository;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.savings.service.SavingsAccountWritePlatformService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BlacklistEffectServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);
    private static final Long ENTRY_ID = 7L;
    private static final Long CLIENT_ID = 3L;

    @Mock
    private BlacklistRepository blacklistRepository;
    @Mock
    private FraudHoldRepository holdRepository;
    @Mock
    private FraudHoldTargetRepository targetRepository;
    @Mock
    private SavingsAccountWritePlatformService savingsService;

    private BlacklistEffectService underTest;

    @BeforeEach
    void setUp() {
        underTest = new BlacklistEffectService(blacklistRepository, holdRepository, targetRepository, savingsService, new FromJsonHelper());
    }

    @Test
    void withdrawalAndDepositBlocksAreAppliedToActiveAccountsAndRecorded() {
        final BlacklistEntryData entry = entry(true).blockWithdrawals(true).blockDeposits(true).build();
        when(blacklistRepository.findEffects(ENTRY_ID)).thenReturn(List.of());
        when(targetRepository.findActiveSavingsAccountIdsOfClient(CLIENT_ID)).thenReturn(List.of(11L, 12L));
        when(targetRepository.areSavingsDebitsBlocked(11L)).thenReturn(false);
        when(targetRepository.areSavingsCreditsBlocked(11L)).thenReturn(false);
        // account 12 already has its debits blocked by someone else: left alone and not recorded
        when(targetRepository.areSavingsDebitsBlocked(12L)).thenReturn(true);
        when(targetRepository.areSavingsCreditsBlocked(12L)).thenReturn(false);

        underTest.sync(entry, TODAY);

        verify(savingsService).blockDebits(eq(11L), any());
        verify(savingsService).blockCredits(eq(11L), any());
        verify(savingsService, never()).blockDebits(eq(12L), any());
        verify(savingsService).blockCredits(eq(12L), any());
        verify(blacklistRepository).insertEffect(ENTRY_ID, BlacklistEffectType.SAVINGS_DEBIT_BLOCK, 11L);
        verify(blacklistRepository).insertEffect(ENTRY_ID, BlacklistEffectType.SAVINGS_CREDIT_BLOCK, 11L);
        verify(blacklistRepository).insertEffect(ENTRY_ID, BlacklistEffectType.SAVINGS_CREDIT_BLOCK, 12L);
        verify(blacklistRepository, never()).insertEffect(ENTRY_ID, BlacklistEffectType.SAVINGS_DEBIT_BLOCK, 12L);
    }

    @Test
    void transfersAloneBlockDebits() {
        final BlacklistEntryData entry = entry(true).blockTransfers(true).build();
        when(blacklistRepository.findEffects(ENTRY_ID)).thenReturn(List.of());
        when(targetRepository.findActiveSavingsAccountIdsOfClient(CLIENT_ID)).thenReturn(List.of(11L));
        when(targetRepository.areSavingsDebitsBlocked(11L)).thenReturn(false);

        underTest.sync(entry, TODAY);

        verify(savingsService).blockDebits(eq(11L), any());
        verify(savingsService, never()).blockCredits(anyLong(), any());
    }

    @Test
    void entryNotInForceLiftsItsBlocksAndPlacesNone() {
        final BlacklistEntryData entry = entry(false).blockWithdrawals(true).build();
        when(blacklistRepository.findEffects(ENTRY_ID))
                .thenReturn(List.of(new BlacklistEffectData(100L, ENTRY_ID, BlacklistEffectType.SAVINGS_DEBIT_BLOCK, 11L)));
        when(blacklistRepository.findOtherInForceEntryNeeding(BlacklistEffectType.SAVINGS_DEBIT_BLOCK, 11L, ENTRY_ID, TODAY))
                .thenReturn(Optional.empty());
        when(holdRepository.findOtherActiveHoldCoveringSavings(11L, -1L)).thenReturn(Optional.empty());
        when(targetRepository.isSavingsAccountActive(11L)).thenReturn(true);
        when(targetRepository.areSavingsDebitsBlocked(11L)).thenReturn(true);

        underTest.sync(entry, TODAY);

        verify(savingsService).unblockDebits(11L);
        verify(blacklistRepository).deleteEffect(100L);
        verify(targetRepository, never()).findActiveSavingsAccountIdsOfClient(anyLong());
    }

    @Test
    void liftingHandsTheBlockToAnotherEntryInForce() {
        when(blacklistRepository.findEffects(ENTRY_ID))
                .thenReturn(List.of(new BlacklistEffectData(100L, ENTRY_ID, BlacklistEffectType.SAVINGS_CREDIT_BLOCK, 11L)));
        when(blacklistRepository.findOtherInForceEntryNeeding(BlacklistEffectType.SAVINGS_CREDIT_BLOCK, 11L, ENTRY_ID, TODAY))
                .thenReturn(Optional.of(8L));

        underTest.liftAll(ENTRY_ID, TODAY);

        verify(blacklistRepository).reassignEffect(100L, 8L);
        verify(savingsService, never()).unblockCredits(anyLong());
    }

    @Test
    void liftingHandsADebitBlockToAnActiveFraudHold() {
        when(blacklistRepository.findEffects(ENTRY_ID))
                .thenReturn(List.of(new BlacklistEffectData(100L, ENTRY_ID, BlacklistEffectType.SAVINGS_DEBIT_BLOCK, 11L)));
        when(blacklistRepository.findOtherInForceEntryNeeding(BlacklistEffectType.SAVINGS_DEBIT_BLOCK, 11L, ENTRY_ID, TODAY))
                .thenReturn(Optional.empty());
        when(holdRepository.findOtherActiveHoldCoveringSavings(11L, -1L)).thenReturn(Optional.of(55L));

        underTest.liftAll(ENTRY_ID, TODAY);

        verify(holdRepository).insertEffect(55L, FraudHoldEffectType.SAVINGS_DEBIT_BLOCK, 11L);
        verify(blacklistRepository).deleteEffect(100L);
        verify(savingsService, never()).unblockDebits(anyLong());
    }

    @Test
    void closedAccountsAreForgottenWithoutChangingThem() {
        when(blacklistRepository.findEffects(ENTRY_ID))
                .thenReturn(List.of(new BlacklistEffectData(100L, ENTRY_ID, BlacklistEffectType.SAVINGS_CREDIT_BLOCK, 11L)));
        when(blacklistRepository.findOtherInForceEntryNeeding(BlacklistEffectType.SAVINGS_CREDIT_BLOCK, 11L, ENTRY_ID, TODAY))
                .thenReturn(Optional.empty());
        when(targetRepository.isSavingsAccountActive(11L)).thenReturn(false);

        underTest.liftAll(ENTRY_ID, TODAY);

        verify(blacklistRepository).deleteEffect(100L);
        verify(savingsService, never()).unblockCredits(anyLong());
    }

    @Test
    void droppingTheDepositFlagLiftsOnlyTheCreditBlock() {
        final BlacklistEntryData entry = entry(true).blockWithdrawals(true).build();
        when(blacklistRepository.findEffects(ENTRY_ID))
                .thenReturn(List.of(new BlacklistEffectData(100L, ENTRY_ID, BlacklistEffectType.SAVINGS_DEBIT_BLOCK, 11L),
                        new BlacklistEffectData(101L, ENTRY_ID, BlacklistEffectType.SAVINGS_CREDIT_BLOCK, 11L)));
        when(blacklistRepository.findOtherInForceEntryNeeding(BlacklistEffectType.SAVINGS_CREDIT_BLOCK, 11L, ENTRY_ID, TODAY))
                .thenReturn(Optional.empty());
        when(targetRepository.isSavingsAccountActive(11L)).thenReturn(true);
        when(targetRepository.areSavingsCreditsBlocked(11L)).thenReturn(true);
        when(targetRepository.findActiveSavingsAccountIdsOfClient(CLIENT_ID)).thenReturn(List.of(11L));
        when(targetRepository.areSavingsDebitsBlocked(11L)).thenReturn(true);

        underTest.sync(entry, TODAY);

        verify(savingsService).unblockCredits(11L);
        verify(blacklistRepository).deleteEffect(101L);
        verify(blacklistRepository, never()).deleteEffect(100L);
        verify(savingsService, never()).blockDebits(anyLong(), any());
    }

    private static BlacklistEntryData.BlacklistEntryDataBuilder entry(boolean inForce) {
        return BlacklistEntryData.builder().id(ENTRY_ID).clientId(CLIENT_ID).status(BlacklistStatus.ACTIVE)
                .sourceType(BlacklistSourceType.MANUAL).reasonName("Confirmed fraud").inForce(inForce);
    }
}
