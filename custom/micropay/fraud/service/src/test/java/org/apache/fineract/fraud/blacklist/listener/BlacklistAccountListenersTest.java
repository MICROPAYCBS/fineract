/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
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
