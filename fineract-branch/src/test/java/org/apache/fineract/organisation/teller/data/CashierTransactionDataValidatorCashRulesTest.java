/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.teller.data;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Projections;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationPropertyData;
import org.apache.fineract.infrastructure.configuration.service.ConfigurationReadPlatformService;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.organisation.teller.domain.Cashier;
import org.apache.fineract.organisation.teller.exception.CashierInsufficientAmountException;
import org.apache.fineract.organisation.teller.service.TellerManagementReadPlatformService;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentType;
import org.apache.fineract.query.QMCashiers;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CashierTransactionDataValidatorCashRulesTest {

    private static final QMCashiers CASHIER = new QMCashiers("c");

    @Mock
    private TellerManagementReadPlatformService tellerManagementReadPlatformService;

    @Mock
    private SQLQueryFactory queryFactory;

    @Mock(answer = Answers.RETURNS_SELF)
    private SQLQuery<Tuple> query;

    @Mock
    private ConfigurationReadPlatformService configurationReadPlatformService;

    private CashierTransactionDataValidator validator;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        this.validator = new CashierTransactionDataValidator(this.tellerManagementReadPlatformService, this.queryFactory,
                this.configurationReadPlatformService);
    }

    private void stubCashierFlags(final boolean requireCashier, final boolean preventOverdraw) {
        lenient().when(this.configurationReadPlatformService.retrieveGlobalConfiguration("require-cashier-for-cash-transactions"))
                .thenReturn(new GlobalConfigurationPropertyData().setEnabled(requireCashier));
        lenient().when(this.configurationReadPlatformService.retrieveGlobalConfiguration("prevent-cashier-overdraw"))
                .thenReturn(new GlobalConfigurationPropertyData().setEnabled(preventOverdraw));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void settleUsesNetCashAndRefusesAnAmountAboveTheTill() {
        stubCashierFlags(false, true);
        when(this.tellerManagementReadPlatformService.retrieveCashierNetCash(1L, "USD")).thenReturn(new BigDecimal("50"));

        assertThrows(CashierInsufficientAmountException.class,
                () -> this.validator.validateSettleCashAndCashOutTransactions(1L, "USD", new BigDecimal("100")));
        assertDoesNotThrow(() -> this.validator.validateSettleCashAndCashOutTransactions(1L, "USD", new BigDecimal("50")));
        verify(this.tellerManagementReadPlatformService, never()).retrieveCashierTransactionsWithSummary(nullable(Long.class), anyBoolean(),
                nullable(LocalDate.class), nullable(LocalDate.class), nullable(String.class), nullable(SearchParameters.class));
    }

    @Test
    void cashOutRefusesAmountAboveTill() {
        stubCashierFlags(false, true);
        // a full-day cashier assignment with id 9 is on duty
        final Cashier onDuty = new Cashier().setIsFullDay(true);
        onDuty.setId(9L);
        when(this.queryFactory.select(CASHIER.id, CASHIER.fullDay, CASHIER.startTime, CASHIER.endTime)).thenReturn(this.query);
        when(this.query.fetch()).thenReturn(List.of(Projections.tuple(CASHIER.id, CASHIER.fullDay, CASHIER.startTime, CASHIER.endTime)
                .newInstance(onDuty.getId(), onDuty.getIsFullDay(), onDuty.getStartTime(), onDuty.getEndTime())));
        when(this.tellerManagementReadPlatformService.retrieveCashierNetCash(9L, "USD")).thenReturn(new BigDecimal("50"));

        assertThrows(CashierInsufficientAmountException.class,
                () -> this.validator.validateCashOut(userWithStaff(), cashPayment(), "USD", new BigDecimal("100")));
        assertDoesNotThrow(() -> this.validator.validateCashOut(userWithStaff(), cashPayment(), "USD", new BigDecimal("50")));
        verify(this.tellerManagementReadPlatformService, never()).retrieveCashierTransactionsWithSummary(nullable(Long.class), anyBoolean(),
                nullable(LocalDate.class), nullable(LocalDate.class), nullable(String.class), nullable(SearchParameters.class));
    }

    @Test
    void cashOutIgnoresNonCashPayments() {
        this.validator.validateCashOut(mock(AppUser.class), nonCashPayment(), "USD", new BigDecimal("100"));

        verify(this.configurationReadPlatformService, never()).retrieveGlobalConfiguration(anyString());
        verify(this.tellerManagementReadPlatformService, never()).retrieveCashierNetCash(any(), any());
        verifyNoInteractions(this.queryFactory);
    }

    @Test
    void cashOutSkipsNetCashWhenOverdrawIsOff() {
        stubCashierFlags(false, false);

        this.validator.validateCashOut(mock(AppUser.class), cashPayment(), "USD", new BigDecimal("100"));

        verify(this.tellerManagementReadPlatformService, never()).retrieveCashierNetCash(any(), any());
    }

    @Test
    void cashOutPassesWhenUserHasNoStaffAndCashierIsNotRequired() {
        stubCashierFlags(false, true);

        this.validator.validateCashOut(mock(AppUser.class), cashPayment(), "USD", new BigDecimal("100"));

        verify(this.tellerManagementReadPlatformService, never()).retrieveCashierNetCash(any(), any());
        verifyNoInteractions(this.queryFactory);
    }

    private static AppUser userWithStaff() {
        final Staff staff = mock(Staff.class);
        when(staff.getId()).thenReturn(4L);
        final AppUser user = mock(AppUser.class);
        when(user.getStaff()).thenReturn(staff);
        return user;
    }

    private static PaymentDetail cashPayment() {
        final PaymentType paymentType = new PaymentType();
        paymentType.setIsCashPayment(true);
        return PaymentDetail.instance(paymentType, null, null, null, null, null);
    }

    private static PaymentDetail nonCashPayment() {
        final PaymentType paymentType = new PaymentType();
        paymentType.setIsCashPayment(false);
        return PaymentDetail.instance(paymentType, null, null, null, null, null);
    }
}
