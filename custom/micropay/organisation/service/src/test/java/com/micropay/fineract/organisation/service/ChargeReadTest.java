/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fineract.organisation.OrganisationDatabase;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.accounting.common.AccountingDropdownReadPlatformService;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityAccessType;
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityVisibilityService;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.service.CurrencyReadPlatformService;
import org.apache.fineract.portfolio.charge.data.ChargeData;
import org.apache.fineract.portfolio.charge.domain.ChargeAppliesTo;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.charge.exception.ChargeNotFoundException;
import org.apache.fineract.portfolio.charge.service.ChargeDropdownReadPlatformService;
import org.apache.fineract.portfolio.charge.service.LoanOfficeIdProvider;
import org.apache.fineract.portfolio.charge.service.SavingsAccountOfficeIdProvider;
import org.apache.fineract.portfolio.common.service.DropdownReadPlatformService;
import org.apache.fineract.portfolio.tax.service.TaxReadPlatformService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

class ChargeReadTest {

    private final OrganisationDatabase db = new OrganisationDatabase();
    private final CurrencyReadPlatformService currencies = mock(CurrencyReadPlatformService.class);
    private final ChargeDropdownReadPlatformService options = mock(ChargeDropdownReadPlatformService.class);
    private final FineractEntityVisibilityService visibility = mock(FineractEntityVisibilityService.class);
    private final LoanOfficeIdProvider loanOffice = mock(LoanOfficeIdProvider.class);
    private final SavingsAccountOfficeIdProvider savingsOffice = mock(SavingsAccountOfficeIdProvider.class);
    private final MicropayChargeReadServiceImpl charges = new MicropayChargeReadServiceImpl(this.currencies, this.options, this.db.jdbc,
            mock(DropdownReadPlatformService.class), this.visibility, mock(AccountingDropdownReadPlatformService.class),
            mock(TaxReadPlatformService.class), mock(ConfigurationDomainService.class), new NamedParameterJdbcTemplate(this.db.jdbc),
            this.loanOffice, this.savingsOffice);

    /** Charge 1 to 4 are for loans, 5 and 6 for savings, 7 for clients, 8 for shares, 9 deleted, 10 switched off. */
    @BeforeEach
    void createCharges() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 15))));
        when(this.visibility.filterVisibleToOffice_ifGlobalConfigEnabled(any(), any(), any(), any()))
                .thenAnswer(call -> call.getArgument(2));
        when(this.visibility.isVisibleToOffice_ifGlobalConfigEnabled(any(), any(), any())).thenReturn(true);
        charge(1, "Loan fee", 1, 1, false);
        charge(2, "Loan instalment fee", 1, 8, false);
        charge(3, "Loan penalty", 1, 9, true);
        charge(4, "Loan tiered fee", 1, 1, false);
        charge(5, "Savings fee", 2, 5, false);
        charge(6, "Savings penalty", 2, 2, true);
        charge(7, "Client fee", 3, 2, false);
        charge(8, "Share fee", 4, 13, false);
        charge(9, "Gone", 1, 1, false);
        charge(10, "Switched off", 1, 1, false);
        this.db.jdbc.update("update m_charge set is_deleted = true where id = 9");
        this.db.jdbc.update("update m_charge set is_active = false where id = 10");
        this.db.jdbc.update("update m_charge set use_charge_tiers = true, fee_on_day = 28, fee_on_month = 2, fee_frequency = 2, "
                + "income_or_liability_account_id = 901, tax_group_id = 1, payment_type_id = 1 where id = 4");
        this.db.jdbc.update("insert into m_charge_tier values (2, 4, 1000, null, 20), (1, 4, 0, 1000, 10), (3, 1, 0, null, 9)");
        this.db.jdbc.update("insert into m_product_loan_charge values (1, 1, 77), (1, 2, null), (1, 9, 1), (1, 10, 1)");
        this.db.jdbc.update("insert into m_savings_product_charge values (1, 5, 66)");
        this.db.jdbc.update("insert into m_share_product_charge values (1, 8)");
        this.db.jdbc.update("insert into m_wc_loan values (1, 'UGX')");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private void charge(final int id, final String name, final int appliesTo, final int time, final boolean penalty) {
        this.db.jdbc.update(
                "insert into m_charge (id, name, amount, currency_code, charge_applies_to_enum, charge_time_enum, "
                        + "charge_payment_mode_enum, charge_calculation_enum, is_penalty) values (?, ?, 5, 'UGX', ?, ?, 0, 1, ?)",
                id, name, appliesTo, time, penalty);
    }

    private static List<Long> ids(final List<ChargeData> charges) {
        return charges.stream().map(ChargeData::getId).toList();
    }

    @Test
    void oneChargeComesWithItsTiersInOrder() {
        final ChargeData tiered = this.charges.retrieveCharge(4L);
        assertThat(tiered.getUseChargeTiers()).isTrue();
        assertThat(tiered.getChargeTiers()).hasSize(2);
        assertThat(tiered.getChargeTiers().get(0).getAmount()).isEqualByComparingTo("10");
        assertThat(tiered.getChargeTiers().get(1).getAmountRangeTo()).isNull();
        assertThat(tiered.getFeeOnMonthDay()).isEqualTo(MonthDay.of(2, 28));
        assertThat(tiered.getIncomeOrLiabilityAccount().getName()).isEqualTo("Fees");
        assertThat(tiered.getTaxGroup()).isNotNull();
        assertThat(tiered.getPaymentTypeOptions().getName()).isEqualTo("Cash");
        assertThatThrownBy(() -> this.charges.retrieveCharge(9L)).isInstanceOf(ChargeNotFoundException.class);
        when(this.visibility.isVisibleToOffice_ifGlobalConfigEnabled(FineractEntityAccessType.OFFICE_ACCESS_TO_CHARGES, null, 4L))
                .thenReturn(false);
        assertThatThrownBy(() -> this.charges.retrieveCharge(4L)).isInstanceOf(ChargeNotFoundException.class);
    }

    @Test
    void listsLeaveOutDeletedCharges() {
        assertThat(ids(this.charges.retrieveAllCharges())).hasSize(9).doesNotContain(9L);
        assertThat(this.charges.retrieveAllChargesForCurrency("USD")).isEmpty();
        assertThat(this.charges.retrieveAllChargesForCurrency("UGX")).hasSize(9);
    }

    @Test
    void eachKindOfAccountGetsItsOwnActiveCharges() {
        assertThat(ids(this.charges.retrieveLoanApplicableFees())).containsExactlyInAnyOrder(1L, 2L, 4L);
        assertThat(ids(this.charges.retrieveLoanApplicablePenalties())).containsExactly(3L);
        assertThat(ids(this.charges.retrieveSavingsProductApplicableCharges(true))).containsExactly(5L);
        assertThat(ids(this.charges.retrieveSavingsProductApplicableCharges(false))).containsExactly(5L, 6L);
        assertThat(ids(this.charges.retrieveSavingsApplicablePenalties())).containsExactly(6L);
        assertThat(ids(this.charges.retrieveAllChargesApplicableToClients())).containsExactly(7L);
        assertThat(ids(this.charges.retrieveSharesApplicableCharges())).containsExactly(8L);
        assertThat(this.charges.retrieveWorkingCapitalLoanAccountApplicableCharges(1L)).isEmpty();
    }

    @Test
    void accountsGetTheChargesOfTheirCurrencyAndBranch() {
        when(this.loanOffice.findOfficeIdByLoanId(40L)).thenReturn(2L);
        when(this.savingsOffice.findOfficeIdBySavingsAccountId(70L)).thenReturn(2L);
        final ChargeTimeType[] except = { ChargeTimeType.INSTALMENT_FEE, ChargeTimeType.OVERDUE_INSTALLMENT };
        assertThat(ids(this.charges.retrieveLoanAccountApplicableCharges(40L, except))).containsExactly(1L, 4L);
        assertThat(ids(this.charges.retrieveLoanAccountApplicableCharges(40L, null))).hasSize(4);
        assertThat(ids(this.charges.retrieveLoanProductApplicableCharges(1L, except))).containsExactly(1L, 4L);
        assertThat(ids(this.charges.retrieveSavingsAccountApplicableCharges(70L))).containsExactlyInAnyOrder(5L, 6L);
        verify(this.visibility, org.mockito.Mockito.times(3))
                .filterVisibleToOffice_ifGlobalConfigEnabled(eq(FineractEntityAccessType.OFFICE_ACCESS_TO_CHARGES), eq(2L), any(), any());
    }

    @Test
    void aProductsOwnAmountReplacesTheChargesAmount() {
        final List<ChargeData> loan = this.charges.retrieveLoanProductCharges(1L);
        assertThat(ids(loan)).containsExactlyInAnyOrder(1L, 2L);
        assertThat(loan).filteredOn(c -> c.getId() == 1L).allSatisfy(c -> assertThat(c.getAmount()).isEqualByComparingTo("77"));
        assertThat(loan).filteredOn(c -> c.getId() == 2L).allSatisfy(c -> assertThat(c.getAmount()).isEqualByComparingTo("5"));
        assertThat(ids(this.charges.retrieveLoanProductCharges(1L, ChargeTimeType.INSTALMENT_FEE))).containsExactly(2L);
        assertThat(this.charges.retrieveSavingsProductCharges(1L).get(0).getAmount()).isEqualByComparingTo("66");
        assertThat(ids(this.charges.retrieveShareProductCharges(1L))).containsExactly(8L);
    }

    @Test
    void theFormOffersTheCurrencies() {
        final CurrencyData ugx = new CurrencyData("UGX", "Uganda Shilling", 0, 1, "USh", "currency.UGX");
        when(this.currencies.retrieveAllowedCurrencies()).thenReturn(List.of(ugx));
        assertThat(this.charges.retrieveNewChargeDetails(null, null).getCurrencyOptions()).hasSize(1);
        this.charges.retrieveNewChargeDetails(ChargeAppliesTo.WORKING_CAPITAL_LOAN.getValue().longValue(), 2L);
        this.charges.retrieveNewChargeDetails(ChargeAppliesTo.WORKING_CAPITAL_LOAN.getValue().longValue(), null);
        verify(this.options, org.mockito.Mockito.times(2)).retrieveCollectionTimeTypes(ChargeAppliesTo.WORKING_CAPITAL_LOAN);
    }
}
