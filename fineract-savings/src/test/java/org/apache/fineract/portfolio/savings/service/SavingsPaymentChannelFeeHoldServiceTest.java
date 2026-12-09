/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import jakarta.persistence.PersistenceException;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeHoldRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountChargeRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountPaymentChannelBlockRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountPaymentChannelChargeRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountPaymentChannelRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsPaymentChannelStatus;
import org.apache.fineract.portfolio.savings.domain.SavingsProductPaymentChannelHoldRepository;
import org.apache.fineract.portfolio.savings.exception.SavingsPaymentChannelSchemaMissingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.jpa.JpaSystemException;

@ExtendWith(MockitoExtension.class)
class SavingsPaymentChannelFeeHoldServiceTest {

    @Mock
    private SavingsProductPaymentChannelHoldRepository productHoldRepository;
    @Mock
    private PaymentTypeHoldRepository paymentTypeHoldRepository;
    @Mock
    private SavingsAccountPaymentChannelBlockRepository accountBlockRepository;
    @Mock
    private SavingsAccountPaymentChannelRepository accountChannelRepository;
    @Mock
    private SavingsAccountPaymentChannelChargeRepository accountChannelChargeRepository;
    @Mock
    private SavingsAccountChargeRepository savingsAccountChargeRepository;

    @InjectMocks
    private SavingsPaymentChannelFeeHoldService service;

    @Test
    void missingAccountChannelTableBecomesUsefulError() {
        final JpaSystemException missingTable = new JpaSystemException(
                new PersistenceException("ERROR: relation \"m_savings_account_payment_channel\" does not exist"));
        when(this.accountChannelRepository.findByPaymentTypeIdAndStatus(7L, SavingsPaymentChannelStatus.ACTIVE.getValue()))
                .thenThrow(missingTable);

        final SavingsPaymentChannelSchemaMissingException exception = assertThrows(SavingsPaymentChannelSchemaMissingException.class,
                () -> this.service.skipMissedCyclesForPaymentType(7L));

        assertEquals("error.msg.savings.payment.channel.schema.missing", exception.getGlobalisationMessageCode());
        assertEquals(SavingsPaymentChannelSchemaMissingException.MESSAGE, exception.getDefaultUserMessage());
        assertSame(missingTable, exception.getCause());
    }

    @Test
    void otherPersistenceFailuresStayUnchanged() {
        final JpaSystemException failure = new JpaSystemException(new PersistenceException("connection reset"));
        when(this.accountChannelRepository.findByPaymentTypeIdAndStatus(7L, SavingsPaymentChannelStatus.ACTIVE.getValue()))
                .thenThrow(failure);

        final JpaSystemException thrown = assertThrows(JpaSystemException.class, () -> this.service.skipMissedCyclesForPaymentType(7L));

        assertSame(failure, thrown);
    }
}
