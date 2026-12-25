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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.micropay.fineract.organisation.OrganisationDatabase;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchClientAccessReadService;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.portfolio.search.data.AdHocQuerySearchRequest;
import org.apache.fineract.portfolio.search.data.AdHocSearchQueryData;
import org.apache.fineract.portfolio.search.data.SearchConditions;
import org.apache.fineract.portfolio.search.data.SearchData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** Kampala has client 10 with loans 40 and 43, Jinja has client 11 and group 15; see organisation-schema.sql. */
class SearchReadTest {

    private static final String KAMPALA = ".2.";
    private static final String JINJA = ".3.";

    private final OrganisationDatabase db = new OrganisationDatabase();
    private final OfficeReadPlatformService offices = mock(OfficeReadPlatformService.class);
    private final CrossBranchClientAccessReadService crossBranch = mock(CrossBranchClientAccessReadService.class);
    private final MicropaySearchReadServiceImpl search = new MicropaySearchReadServiceImpl(new NamedParameterJdbcTemplate(this.db.jdbc),
            mock(LoanProductReadPlatformService.class), this.offices, this.db.sql, this.crossBranch, this.db.context);
    private MockedStatic<MoneyHelper> rounding;

    @BeforeEach
    void setRounding() {
        this.rounding = mockStatic(MoneyHelper.class);
        this.rounding.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
    }

    @AfterEach
    void closeRounding() {
        this.rounding.close();
    }

    private List<SearchData> find(final String text, final String resource, final String hierarchy) {
        return this.search.retriveMatchingData(new SearchConditions(text, resource, false, hierarchy));
    }

    private static List<String> found(final List<SearchData> rows) {
        return rows.stream().map(row -> row.getEntityType() + " " + row.getEntityId()).toList();
    }

    @Test
    void clientsAreFoundByNameNumberExternalIdPhoneAndDocument() {
        assertThat(found(find("nakato", "clients", "."))).containsExactlyInAnyOrder("CLIENT 10", "CLIENT 11");
        assertThat(found(find("nakato", "clients", KAMPALA))).containsExactly("CLIENT 10");
        for (String text : List.of("000010", "ext-10", "700000010")) {
            assertThat(found(find(text, "clients", "."))).as(text).containsExactly("CLIENT 10");
        }
        assertThat(found(find("cm-77", "clientIdentifiers", "."))).containsExactly("CLIENTIDENTIFIER 10".replace("10", "1"));
        assertThat(found(find("cm-77", "clientIdentifiers", JINJA))).isEmpty();
        assertThat(this.search.retriveMatchingData(new SearchConditions("nakato", "clients", true, "."))).isEmpty();
        assertThat(find("000010", "clients", ".").get(0).getEntityStatus().getValue()).isEqualTo("Active");
    }

    @Test
    void groupAccountsAreFoundInTheBranchOfTheGroupOnly() {
        assertThat(found(find("L-42", "loans", JINJA))).containsExactly("LOAN 42");
        assertThat(found(find("S-71", "savings", JINJA))).containsExactly("SAVING 71");
        assertThat(found(find("L-42", "loans", KAMPALA))).isEmpty();
        assertThat(found(find("S-71", "savings", KAMPALA))).isEmpty();
        assertThat(find("L-42", "loans", ".").get(0).getParentType()).isEqualTo("group");
        assertThat(find("L-40", "loans", ".").get(0).getParentType()).isEqualTo("client");
        when(this.crossBranch.isCrossBranchClientAccessEnabledForCurrentUser()).thenReturn(true);
        assertThat(found(find("L-42", "loans", KAMPALA))).containsExactly("LOAN 42");
    }

    @Test
    void groupsCentresAndSharesAreFound() {
        assertThat(found(find("a", "groups", "."))).containsExactlyInAnyOrder("GROUP 15", "CENTER 16");
        assertThat(found(find("a", "groups", KAMPALA))).containsExactly("CENTER 16");
        assertThat(found(find("sh-", "shares", KAMPALA))).containsExactly("SHARE 80");
        assertThat(found(find("sh-", "shares", JINJA))).isEmpty();
    }

    @Test
    void transactionsAreFoundByIdReferenceAndReceipt() {
        this.db.jdbc.update("insert into m_loan_transaction (id, loan_id, transaction_type_enum, payment_detail_id, external_id) "
                + "values (501, 40, 2, 1, 'LX-1'), (502, 40, 1, 1, 'LX-2')");
        this.db.jdbc.update("insert into m_savings_account_transaction (id, savings_account_id, transaction_type_enum, "
                + "payment_detail_id, external_id, ref_no) values (601, 70, 1, 1, 'SX-1', 'REF-9'), (602, 70, 2, null, null, null)");
        assertThat(find("501", "loanTransactions", ".")).extracting(SearchData::getTransactionId).containsExactly(501L);
        assertThat(find("lx-", "loanTransactions", ".")).as("a disbursement is no repayment").hasSize(1);
        assertThat(find("rc-1", "loanTransactions,savingsTransactions", ".")).hasSize(2);
        assertThat(find("rc-1", "loanTransactions,savingsTransactions", JINJA)).isEmpty();
        assertThat(find("ref-9", "savingsTransactions", ".")).extracting(SearchData::getTransactionType).containsExactly("deposit");
        assertThat(find("602", "savingsTransactions", ".")).extracting(SearchData::getTransactionType).containsExactly("withdrawal");
    }

    @Test
    void everythingIsSearchedUnlessAResourceIsNamed() {
        assertThat(found(find("0", null, "."))).contains("CLIENT 10", "LOAN 40", "SAVING 70", "SHARE 80");
        assertThat(find("0", "nothing", ".")).isEmpty();
        assertThat(find(" ", "loanTransactions", ".")).isEmpty();
    }

    // ---- advanced loan search

    private List<AdHocSearchQueryData> loans(final AdHocQuerySearchRequest request) {
        return this.search.retrieveAdHocQueryMatchingData(request);
    }

    private static AdHocQuerySearchRequest.AdHocQuerySearchRequestBuilder all() {
        return AdHocQuerySearchRequest.builder();
    }

    @Test
    void loanTotalsCoverTheUsersBranchesOnly() {
        assertThat(loans(all().build())).extracting(AdHocSearchQueryData::getOfficeName).containsExactlyInAnyOrder("Kampala", "Jinja");
        this.db.userOf(2, null, 100L);
        final List<AdHocSearchQueryData> own = loans(all().build());
        assertThat(own).hasSize(1);
        assertThat(own.get(0).getOfficeName()).isEqualTo("Kampala");
        assertThat(own.get(0).getCount()).isEqualTo(2);
        assertThat(own.get(0).getLoanOutStanding()).isEqualByComparingTo("400");
        assertThat(own.get(0).getPercentage()).isEqualTo(40.0);
        assertThat(loans(all().offices(List.of(3L)).build())).isEmpty();
    }

    @Test
    void loansWithNothingToRepayAreCountedWithoutAPercentage() {
        this.db.jdbc.update("delete from m_loan where id <> 43");
        final List<AdHocSearchQueryData> rows = loans(all().build());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getPercentage()).isZero();
        assertThat(loans(all().includeOutStandingAmountPercentage(true).outStandingAmountPercentageCondition(">")
                .outStandingAmountPercentage(BigDecimal.ZERO).build())).isEmpty();
    }

    @Test
    void loansAreFilteredByStatusProductAndDate() {
        assertThat(loans(all().loanStatus(List.of("active")).offices(List.of(2L)).build()).get(0).getCount()).isEqualTo(1);
        assertThat(loans(all().loanStatus(List.of("overpaid", "closed", "writeoff")).build())).isEmpty();
        assertThat(loans(all().loanStatus(List.of("all")).offices(List.of(2L)).build()).get(0).getCount()).isEqualTo(2);
        assertThat(loans(all().loanProducts(List.of(9L)).build())).isEmpty();
        assertThat(loans(all().loanProducts(List.of(1L)).build())).hasSize(2);
        final LocalDate second = LocalDate.of(2026, 11, 2);
        for (String option : List.of("approvalDate", "createdDate", "disbursalDate")) {
            assertThat(loans(all().loanDateOption(option).loanFromDate(second).loanToDate(second).build())).as(option)
                    .hasSize("approvalDate".equals(option) ? 2 : 0);
        }
    }

    @Test
    void loansAreFilteredByWhatIsOutstanding() {
        final BigDecimal n400 = new BigDecimal(400);
        assertThat(loans(all().includeOutstandingAmount(true).outstandingAmountCondition(" = ").outstandingAmount(n400).build()))
                .hasSize(1);
        assertThat(loans(all().includeOutstandingAmount(true).outstandingAmountCondition("BETWEEN").minOutstandingAmount(n400)
                .maxOutstandingAmount(new BigDecimal(3000)).build())).hasSize(2);
        assertThat(loans(all().includeOutStandingAmountPercentage(true).outStandingAmountPercentageCondition("between")
                .minOutStandingAmountPercentage(new BigDecimal(90)).maxOutStandingAmountPercentage(new BigDecimal(100))
                .includeOutstandingAmount(true).outstandingAmountCondition(">=").outstandingAmount(n400).build())).hasSize(1);
    }

    @Test
    void conditionsAreTakenFromAFixedList() {
        for (AdHocQuerySearchRequest wrong : List.of(all().loanDateOption("today").build(), all().includeOutstandingAmount(true).build(),
                all().outstandingAmountCondition("> 0 or 1=1 --").build(),
                all().includeOutStandingAmountPercentage(true).outStandingAmountPercentageCondition("like").build())) {
            assertThatThrownBy(() -> loans(wrong)).isInstanceOf(PlatformApiDataValidationException.class);
        }
    }

    @Test
    void theFormOffersTheUsersOffices() {
        final OfficeData kampala = OfficeData.dropdown(2L, "Kampala", "Kampala");
        when(this.offices.retrieveAllOfficesForDropdown()).thenReturn(List.of(kampala));
        assertThat(this.search.retrieveAdHocQueryTemplate().getOffices()).containsExactly(kampala);
    }
}
