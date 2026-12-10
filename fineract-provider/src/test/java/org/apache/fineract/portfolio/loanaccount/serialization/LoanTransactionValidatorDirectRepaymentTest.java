/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.loanaccount.serialization;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationPropertyData;
import org.apache.fineract.infrastructure.configuration.service.ConfigurationReadPlatformService;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanTransactionValidatorDirectRepaymentTest {

    @Mock
    private ConfigurationReadPlatformService configurationReadPlatformService;

    private LoanTransactionValidatorImpl validator;

    @BeforeEach
    void setUp() {
        validator = new LoanTransactionValidatorImpl(null, null, null, null, null, null, null, null, null, null, null, null,
                configurationReadPlatformService, null);
    }

    private void allowDirectLoanRepayments(final boolean enabled) {
        final GlobalConfigurationPropertyData property = new GlobalConfigurationPropertyData().setEnabled(enabled);
        when(configurationReadPlatformService.retrieveGlobalConfiguration("allow-direct-loan-repayments")).thenReturn(property);
    }

    @Test
    void validateDirectLoanRepaymentPermitted_whenEnabled_allowsRepayment() {
        allowDirectLoanRepayments(true);

        assertDoesNotThrow(() -> validator.validateDirectLoanRepaymentPermitted(LoanTransactionType.REPAYMENT, false));
    }

    @Test
    void validateDirectLoanRepaymentPermitted_whenDisabled_blocksRepayment() {
        allowDirectLoanRepayments(false);

        assertThrows(GeneralPlatformDomainRuleException.class,
                () -> validator.validateDirectLoanRepaymentPermitted(LoanTransactionType.REPAYMENT, false));
    }

    @Test
    void validateDirectLoanRepaymentPermitted_whenDisabled_blocksRecoveryRepayment() {
        allowDirectLoanRepayments(false);

        assertThrows(GeneralPlatformDomainRuleException.class,
                () -> validator.validateDirectLoanRepaymentPermitted(LoanTransactionType.REPAYMENT, true));
    }

    @Test
    void validateDirectLoanRepaymentPermitted_whenDisabled_blocksDownPayment() {
        allowDirectLoanRepayments(false);

        assertThrows(GeneralPlatformDomainRuleException.class,
                () -> validator.validateDirectLoanRepaymentPermitted(LoanTransactionType.DOWN_PAYMENT, false));
    }

    @Test
    void validateDirectLoanRepaymentPermitted_whenDisabled_allowsChargeRefund() {
        allowDirectLoanRepayments(false);

        assertDoesNotThrow(() -> validator.validateDirectLoanRepaymentPermitted(LoanTransactionType.CHARGE_REFUND, false));
    }
}
