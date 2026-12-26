/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.portfolio.loanaccount.exception.LoanNotFoundException;
import org.apache.fineract.scoring.ScoringDatabase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ScoringAccessTest {

    private final ScoringDatabase database = new ScoringDatabase();
    private final ScoringAccess access = this.database.access;

    @BeforeEach
    void createLoans() {
        this.database.client(20, 2);
        this.database.client(24, 4);
        this.database.client(23, 3);
        this.database.loan(200, 20L, 100);
        this.database.loan(240, 24L, 100);
        this.database.loan(230, 23L, 100);
        this.database.loan(300, null, 100);
        this.database.userOf(".2.");
    }

    @AfterEach
    void tearDown() {
        ScoringDatabase.close();
    }

    @Test
    void ownBranchesAreReadAndChanged() {
        assertDoesNotThrow(() -> {
            this.access.requireReadableClient(20L);
            this.access.requireReadableClient(24L);
            this.access.requireReadableLoan(240L);
            this.access.requireOwnLoan(200L);
        });
    }

    @Test
    void otherBranchesAreNotFoundAndNotChanged() {
        assertThrows(ClientNotFoundException.class, () -> this.access.requireReadableClient(23L));
        assertThrows(LoanNotFoundException.class, () -> this.access.requireReadableLoan(230L));
        assertThrows(LoanNotFoundException.class, () -> this.access.requireReadableLoan(300L), "a group loan of another branch");
        assertThrows(NoAuthorizationException.class, () -> this.access.requireOwnLoan(230L));
    }

    @Test
    void whoMayViewOtherBranchesReadsButDoesNotChange() {
        when(this.database.crossBranch.isCrossBranchClientAccessEnabledForCurrentUser()).thenReturn(true);
        assertDoesNotThrow(() -> {
            this.access.requireReadableClient(23L);
            this.access.requireReadableLoan(300L);
        });
        assertThrows(NoAuthorizationException.class, () -> this.access.requireOwnLoan(230L));
    }

    @Test
    void whatDoesNotExistIsNotFound() {
        when(this.database.crossBranch.isCrossBranchClientAccessEnabledForCurrentUser()).thenReturn(true);
        assertThrows(ClientNotFoundException.class, () -> this.access.requireReadableClient(1L));
        assertThrows(LoanNotFoundException.class, () -> this.access.requireReadableLoan(1L));
        assertThrows(LoanNotFoundException.class, () -> this.access.requireOwnLoan(1L));
    }
}
