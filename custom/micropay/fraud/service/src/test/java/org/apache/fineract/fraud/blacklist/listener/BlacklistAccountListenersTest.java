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
package org.apache.fineract.fraud.blacklist.listener;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.fraud.blacklist.data.BlacklistFlag;
import org.apache.fineract.fraud.blacklist.service.BlacklistMaintenanceService;
import org.apache.fineract.fraud.blacklist.service.BlacklistRepository;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BlacklistAccountListenersTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);

    @Mock
    private BusinessEventNotifierService notifierService;
    @Mock
    private BlacklistRepository repository;
    @Mock
    private BlacklistMaintenanceService maintenanceService;

    private BlacklistAccountListeners underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kampala", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        underTest = new BlacklistAccountListeners(notifierService, repository, maintenanceService);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void refusesAnAccountWhileAnEntryBlocksAccountOpening() {
        when(repository.hasInForceEntryWith(3L, BlacklistFlag.BLOCK_ACCOUNT_OPENING, TODAY)).thenReturn(true);

        final GeneralPlatformDomainRuleException e = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.refuseIfBlocked(3L, BlacklistFlag.BLOCK_ACCOUNT_OPENING, "savings account"));
        assertEquals("error.msg.client.blacklisted.account.opening", e.getGlobalisationMessageCode());
    }

    @Test
    void refusesALoanWhileAnEntryBlocksLoanApplications() {
        when(repository.hasInForceEntryWith(3L, BlacklistFlag.BLOCK_LOAN_APPLICATION, TODAY)).thenReturn(true);

        final GeneralPlatformDomainRuleException e = assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.refuseIfBlocked(3L, BlacklistFlag.BLOCK_LOAN_APPLICATION, "loan"));
        assertEquals("error.msg.client.blacklisted.loan.application", e.getGlobalisationMessageCode());
    }

    @Test
    void letsApplicationsThroughWithoutAnEntryInForceOrWithoutAClient() {
        when(repository.hasInForceEntryWith(3L, BlacklistFlag.BLOCK_ACCOUNT_OPENING, TODAY)).thenReturn(false);

        assertDoesNotThrow(() -> underTest.refuseIfBlocked(3L, BlacklistFlag.BLOCK_ACCOUNT_OPENING, "share account"));
        assertDoesNotThrow(() -> underTest.refuseIfBlocked(null, BlacklistFlag.BLOCK_ACCOUNT_OPENING, "savings account"));
        verify(repository, times(1)).hasInForceEntryWith(any(), any(), any());
    }
}
