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
/*
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.domain;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchTransactionAccessService;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SavingsAccountRepositoryWrapperTest {

    private static final Long SAVINGS_ID = 1L;
    private static final String ACCOUNT_OFFICE_HIERARCHY = ".2.5.";

    @Mock
    private SavingsAccountRepository repository;

    @Mock
    private PlatformSecurityContext context;

    @Mock
    private CrossBranchTransactionAccessService crossBranch;

    @InjectMocks
    private SavingsAccountRepositoryWrapper underTest;

    private SavingsAccount account;

    @BeforeEach
    void setUp() {
        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(ACCOUNT_OFFICE_HIERARCHY);
        account = mock(SavingsAccount.class);
        when(account.office()).thenReturn(office);
        when(repository.findById(SAVINGS_ID)).thenReturn(Optional.of(account));
    }

    @Test
    void findOneInUserScopeReturnsAccountWhenUserHasAccessToAccountOffice() {
        final SavingsAccount result = underTest.findOneInUserScope(SAVINGS_ID, false);

        assertSame(account, result);
        verify(context).validateAccessRights(ACCOUNT_OFFICE_HIERARCHY);
    }

    @Test
    void findOneInUserScopeThrowsWhenAccountOfficeIsOutsideUserHierarchy() {
        doThrow(new NoAuthorizationException("The user doesn't have enough permissions to access the resource.")).when(context)
                .validateAccessRights(ACCOUNT_OFFICE_HIERARCHY);

        assertThrows(NoAuthorizationException.class, () -> underTest.findOneInUserScope(SAVINGS_ID, false));
    }

    @Test
    void tellerTransactionsReachAnotherBranchOnlyWithCrossBranchAccess() {
        doThrow(new NoAuthorizationException("The user doesn't have enough permissions to access the resource.")).when(context)
                .validateAccessRights(ACCOUNT_OFFICE_HIERARCHY);

        assertThrows(NoAuthorizationException.class, () -> underTest.findOneForTellerTransaction(SAVINGS_ID, false));

        when(crossBranch.isCrossBranchTransactionEnabledForCurrentUser()).thenReturn(true);
        assertSame(account, underTest.findOneForTellerTransaction(SAVINGS_ID, false));
        assertThrows(NoAuthorizationException.class, () -> underTest.findOneInUserScope(SAVINGS_ID, false));
    }

    @Test
    void tellerTransactionsInTheOwnBranchNeedNoCrossBranchAccess() {
        assertSame(account, underTest.findOneForTellerTransaction(SAVINGS_ID, false));
    }
}
