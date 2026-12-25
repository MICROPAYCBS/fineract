/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.hold.service;

import static org.apache.fineract.fraud.FraudDatabase.CHECKER;
import static org.apache.fineract.fraud.FraudDatabase.MAKER;
import static org.apache.fineract.fraud.FraudDatabase.command;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.apache.fineract.fraud.FraudDatabase;
import org.apache.fineract.fraud.SavingsBlocks;
import org.apache.fineract.fraud.blacklist.service.BlacklistRepository;
import org.apache.fineract.fraud.hold.data.FraudHoldData;
import org.apache.fineract.fraud.hold.data.FraudHoldEntityType;
import org.apache.fineract.fraud.hold.data.FraudHoldSource;
import org.apache.fineract.fraud.hold.data.FraudHoldStatus;
import org.apache.fineract.fraud.hold.exception.FraudHoldNotFoundException;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.loanaccount.service.LoanWritePlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Holds with their real SQL: what they block, who takes a block over, and what is left after a release. */
class FraudHoldOnDatabaseTest {

    private final FraudDatabase db = new FraudDatabase();
    private final AppUser user = mock(AppUser.class);
    private final FraudHoldRepository holds = new FraudHoldRepository(db.jdbc());
    private final FraudHoldReadService reader = new FraudHoldReadService(holds);
    private FraudHoldWriteService underTest;
    private Long client;
    private Long savings;

    @BeforeEach
    void setUp() {
        FraudDatabase.signIn();
        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(user);
        when(user.getId()).thenReturn(MAKER);
        final LoanWritePlatformService loans = mock(LoanWritePlatformService.class);
        when(loans.markLoanAsFraud(anyLong(), any())).thenAnswer(call -> {
            db.set("m_loan", call.getArgument(0), "is_fraud",
                    call.<JsonCommand>getArgument(1).booleanPrimitiveValueOfParameterNamed("fraud"));
            return null;
        });
        final FraudHoldTargetRepository targets = new FraudHoldTargetRepository(db.jdbc());
        final FromJsonHelper json = new FromJsonHelper();
        underTest = new FraudHoldWriteService(context, new FraudHoldDataValidator(json), holds, targets,
                new FraudHoldEffectService(holds, targets, SavingsBlocks.on(db), loans, json, new BlacklistRepository(db.jdbc())));
        client = db.client("Brian Okello");
        savings = db.savings(client, "UGX");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aHoldIsStoredWithWhatItBlockedAndHowItEnded() {
        final Long id = hold("SAVINGS_ACCOUNT", savings,
                "Velocity spike\", \"source\": \"FRAUD_ENGINE\", \"externalReference\": \"alert-5");
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK_DEBIT);

        when(user.getId()).thenReturn(CHECKER);
        release(id, "{\"note\": \"Verified\"}");

        final FraudHoldData stored = reader.retrieveHold(id);
        assertThat(stored.getStatus()).isEqualTo(FraudHoldStatus.RELEASED);
        assertThat(stored.getSource()).isEqualTo(FraudHoldSource.FRAUD_ENGINE);
        assertThat(stored.getExternalReference()).isEqualTo("alert-5");
        assertThat(stored.getReason()).isEqualTo("Velocity spike");
        assertThat(stored.getReleasedBy()).isEqualTo(CHECKER);
        assertThat(stored.getReleaseNote()).isEqualTo("Verified");
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.NONE);
        assertThatThrownBy(() -> release(id, "{}")).hasMessageContaining("not active");
        assertThatThrownBy(() -> reader.retrieveHold(999L)).isInstanceOf(FraudHoldNotFoundException.class);
    }

    @Test
    void theListIsNarrowedByCustomerTypeAndStatusNewestFirst() {
        final Long onAccount = hold("SAVINGS_ACCOUNT", savings, "One");
        final Long onClient = hold("CLIENT", client, "Two");
        release(onAccount, "{}");

        assertThat(reader.retrieveHolds(null, null, null, null)).extracting(FraudHoldData::getId).containsExactly(onClient, onAccount);
        assertThat(reader.retrieveHolds(null, null, null, 1)).extracting(FraudHoldData::getId).containsExactly(onClient);
        assertThat(reader.retrieveHolds(FraudHoldEntityType.CLIENT, client, FraudHoldStatus.ACTIVE, 10)).extracting(FraudHoldData::getId)
                .containsExactly(onClient);
        assertThat(reader.retrieveHolds(FraudHoldEntityType.CLIENT, client, FraudHoldStatus.RELEASED, 10)).isEmpty();
    }

    @Test
    void aSecondHoldKeepsTheAccountBlockedUntilItIsReleasedToo() {
        final Long onAccount = hold("SAVINGS_ACCOUNT", savings, "One");
        final Long onClient = hold("CLIENT", client, "Two");

        release(onAccount, "{}");
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK_DEBIT);
        assertThat(holds.findEffects(onClient)).hasSize(1);

        release(onClient, "{}");
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.NONE);
    }

    @Test
    void aBlockMadeByHandStaysWhenTheHoldIsReleased() {
        db.set("m_savings_account", savings, "sub_status_enum", SavingsBlocks.BLOCK_DEBIT);
        final Long id = hold("CLIENT", client, "One");
        assertThat(holds.findEffects(id)).isEmpty();

        release(id, "{}");

        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK_DEBIT);
    }

    @Test
    void aHoldIsReleasedWhenAnAccountHasBeenClosedOrUnblockedSince() {
        final Long closed = db.savings(client, "UGX");
        final Long unblocked = db.savings(client, "UGX");
        final Long id = hold("CLIENT", client, "One");
        db.set("m_savings_account", closed, "status_enum", 600);
        db.set("m_savings_account", unblocked, "sub_status_enum", SavingsBlocks.NONE);

        release(id, "{}");

        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.NONE);
        assertThat(holds.findEffects(id)).isEmpty();
        assertThat(reader.retrieveHold(id).getStatus()).isEqualTo(FraudHoldStatus.RELEASED);
    }

    @Test
    void aMaturedDepositIsBlockedAndUnblockedToo() {
        final Long maturing = db.savings(client, "UGX");
        final Long first = hold("CLIENT", client, "One");
        db.set("m_savings_account", maturing, "status_enum", 800);
        release(first, "{}");
        assertThat(SavingsBlocks.of(db, maturing)).isEqualTo(SavingsBlocks.NONE);

        final Long second = hold("CLIENT", client, "y".repeat(500));
        assertThat(SavingsBlocks.of(db, maturing)).isEqualTo(SavingsBlocks.BLOCK_DEBIT);
        release(second, "{}");
        assertThat(SavingsBlocks.of(db, maturing)).isEqualTo(SavingsBlocks.NONE);
    }

    @Test
    void theLongestReasonFitsTheAccountsReason() {
        final Long id = hold("SAVINGS_ACCOUNT", savings, "x".repeat(500));

        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK_DEBIT);
        assertThat(reader.retrieveHold(id).getReason()).hasSize(500);
    }

    @Test
    void aLoanIsFlaggedAndUnflaggedAndTargetsMustExist() {
        final Long loan = db.row("m_loan", Map.of("client_id", client, "account_no", "L1", "currency_code", "UGX", "is_fraud", false));
        final Long id = hold("LOAN", loan, "Forged papers");
        assertThat(isFraud(loan)).isTrue();
        assertThat(holds.findOtherActiveHoldCoveringLoan(loan, -1L)).contains(id);
        release(id, "{}");
        assertThat(isFraud(loan)).isFalse();

        for (String type : new String[] { "CLIENT", "SAVINGS_ACCOUNT", "LOAN" }) {
            assertThatThrownBy(() -> hold(type, 9999L, "x")).hasMessageContaining("does not exist");
        }
    }

    private boolean isFraud(Long loan) {
        return Boolean.TRUE.equals(db.jdbc().queryForObject("SELECT is_fraud FROM m_loan WHERE id = ?", Boolean.class, loan));
    }

    private Long hold(String type, Long id, String reason) {
        return underTest.createHold(command("{\"entityType\": \"" + type + "\", \"entityId\": " + id + ", \"reason\": \"" + reason + "\"}"))
                .getResourceId();
    }

    private void release(Long id, String json) {
        underTest.releaseHold(id, command(json));
    }
}
