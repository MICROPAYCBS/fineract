/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.liquidity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.apache.fineract.accounting.producttoaccountmapping.domain.ProductToGLAccountMappingRepository;
import org.apache.fineract.treasury.data.TreasuryAgentFloatData;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountType;
import org.apache.fineract.treasury.exception.TreasuryAgentFloatNotFoundException;
import org.apache.fineract.treasury.exception.TreasuryFloatRequestNotFoundException;
import org.apache.fineract.treasury.repricing.DealRepricingSource;
import org.apache.fineract.treasury.repricing.LoanRepricingSource;
import org.apache.fineract.treasury.repricing.RepricingPosition;
import org.apache.fineract.treasury.repricing.SavingsRepricingSource;
import org.apache.fineract.treasury.repricing.TermDepositRepricingSource;
import org.apache.fineract.treasury.repricing.TreasuryAccountRepricingSource;
import org.apache.fineract.treasury.service.TreasuryAgentFloatReadPlatformService;
import org.apache.fineract.treasury.service.TreasuryBalanceReader;
import org.apache.fineract.treasury.service.TreasuryReferenceDataLookup;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * The queries behind the liquidity ladder, the repricing gap, agent floats and reference checks, on an in-memory
 * database.
 */
class TreasuryQueriesTest {

    private final JdbcTemplate db = database();
    private final NamedParameterJdbcTemplate named = new NamedParameterJdbcTemplate(this.db);

    @Test
    void agentFloatsWithTheirLevelAndWhatIsOnTheWay() {
        final TreasuryAgentFloatReadPlatformService reads = new TreasuryAgentFloatReadPlatformService(this.named);
        final TreasuryAgentFloatData one = reads.retrieveAgentFloat(1L);
        assertThat(one.levelStatus()).isEqualTo("BELOW_MIN");
        assertThat(one).extracting("clientId", "officeId", "status").containsExactly(20L, 2L, "ACTIVE");
        assertThat(one.toString()).contains("Agent One", "Branch", "S30", "FLOAT", "40.000000", "15.000000");
        assertThat(reads.retrieveAgentFloats(null, null, null, " ")).hasSize(2);
        assertThat(reads.retrieveAgentFloats(2L, 20L, " active ", "below_min")).hasSize(1);
        assertThat(reads.retrieveAgentFloats(2L, null, "SUSPENDED", null)).isEmpty();
        assertThrows(TreasuryAgentFloatNotFoundException.class, () -> reads.retrieveAgentFloat(9L));
        assertThat(reads.retrieveRequests(null, null)).hasSize(5).first().extracting("id").isEqualTo(5L);
        assertThat(reads.retrieveRequests(1L, "approved")).hasSize(2);
        assertThat(reads.retrieveRequest(3L)).extracting("requestType", "clientId", "status").containsExactly("TOPUP", 20L, "EXECUTED");
        assertThrows(TreasuryFloatRequestNotFoundException.class, () -> reads.retrieveRequest(9L));
    }

    @Test
    void referenceDataIsLookedUp() {
        final TreasuryReferenceDataLookup lookup = new TreasuryReferenceDataLookup(this.db,
                mock(ProductToGLAccountMappingRepository.class));
        assertTrue(lookup.findGlAccount(1L).orElseThrow().isAssetDetail());
        assertFalse(lookup.findGlAccount(2L).orElseThrow().isAssetDetail());
        assertFalse(lookup.findGlAccount(2L).orElseThrow().isDetail());
        assertFalse(lookup.findGlAccount(3L).orElseThrow().isAssetDetail());
        assertTrue(lookup.findGlAccount(3L).orElseThrow().disabled());
        assertThat(lookup.findGlAccount(9L)).isEmpty();
        assertTrue(lookup.officeExists(1L));
        assertFalse(lookup.officeExists(9L));
        assertTrue(lookup.isOrganisationCurrency("UGX"));
        assertFalse(lookup.isOrganisationCurrency("EUR"));
        assertEquals(0, lookup.decimalPlaces("UGX"));
        assertEquals(2, lookup.decimalPlaces("EUR"));
        assertEquals(List.of("UGX", "USD"), lookup.organisationCurrencies());
        assertEquals(Optional.of("AAA"), lookup.codeValueName(5L));
        assertThat(lookup.codeValueName(6L)).isEmpty();
        assertTrue(lookup.isActivePaymentType(1L));
        assertFalse(lookup.isActivePaymentType(2L));
        assertTrue(lookup.isCashPaymentType(1L));
        assertFalse(lookup.isCashPaymentType(3L));
        assertFalse(lookup.isCashPaymentType(9L));
        assertTrue(lookup.findClientSavingsAccount(30L).orElseThrow().isActive());
        assertFalse(lookup.findClientSavingsAccount(33L).orElseThrow().isActive());
        assertEquals(2L, lookup.findClientSavingsAccount(30L).orElseThrow().officeId());
        assertThat(lookup.savingsFundSourceGlAccount(1L, 1L)).as("nothing mapped").isEmpty();
    }

    @Test
    void theLadderTakesWhatIsOwedAndNothingClosed() {
        final Assumptions rates = new Assumptions(
                List.of(LadderFixtures.row(AssumptionType.FLOAT_DEMAND, LadderSourceCode.AGENT_FLOAT, null, null, 7, null, "100")));
        final LadderContext all = LadderFixtures.context(rates);
        final LadderContext branch = new LadderContext(all.asOf(), "UGX", 2L, all.buckets(), rates, 2);

        assertThat(amounts(new LoanLadderSource(this.named).flows(all))).contains("LOAN_PRINCIPAL 2026-10-20 150",
                "LOAN_PRINCIPAL 2026-10-25 90");
        assertThat(amounts(new LoanLadderSource(this.named).flows(branch))).containsExactly("LOAN_PRINCIPAL 2026-10-25 90");
        assertThat(sum(new SavingsLadderSource(this.named).flows(all))).isNegative();
        assertThat(amounts(new TermDepositLadderSource(this.named).flows(all))).hasSize(1).first().asString().endsWith("2026-10-20 -1100");
        assertThat(new TermDepositLadderSource(this.named).flows(branch)).isEmpty();
        assertThat(sum(new CommitmentLadderSource(this.named).flows(all))).as("the approved, not the requested, amount")
                .isEqualByComparingTo("-350");

        final DealLadderSource deals = new DealLadderSource(this.named);
        assertThat(amounts(deals.flows(all))).containsExactlyInAnyOrder("DEAL_SETTLEMENT 2026-10-17 -2000",
                "DEAL_PRINCIPAL 2026-10-30 4000", "DEAL_INTEREST 2026-10-30 50", "DEAL_PRINCIPAL 2026-11-17 2000");
        assertThat(amounts(deals.flows(branch))).containsExactlyInAnyOrder("DEAL_SETTLEMENT 2026-10-17 -2000",
                "DEAL_PRINCIPAL 2026-11-17 2000");
        assertThat(amounts(deals.inflows(List.of(1L)))).containsExactly("DEAL_PRINCIPAL 2026-10-30 4000", "DEAL_INTEREST 2026-10-30 50");
        assertThat(deals.inflows(List.of())).isEmpty();

        // 300 topped up less 100 swept over seven days: the same again in the seven days from day 2
        final List<LadderFlow> demand = new AgentFloatLadderSource(this.named).flows(all);
        assertThat(demand.get(1).amount()).isEqualByComparingTo("-200");
        assertThat(new AgentFloatLadderSource(this.named).flows(branch)).as("the float is head office's").isEmpty();
        assertThat(new AgentFloatLadderSource(this.named).flows(LadderFixtures.context(Assumptions.NONE))).isEmpty();
    }

    @Test
    void repricingTakesTheSameBooks() {
        final LadderContext all = LadderFixtures.context(new Assumptions(
                List.of(LadderFixtures.row(AssumptionType.REPRICING_DIST, LadderSourceCode.SAVINGS, null, "ON", null, null, "100"))));
        final List<RepricingPosition> loans = new LoanRepricingSource(this.named).positions(all);
        assertThat(loans.stream().map(p -> p.rateType() + " " + p.repricingDate() + " " + p.amount().stripTrailingZeros().toPlainString()))
                .containsExactlyInAnyOrder("FIXED 2026-10-20 80", "FLOATING 2026-12-01 90", "NON_SENSITIVE null 70");
        assertThat(total(new SavingsRepricingSource(this.named).positions(all))).isEqualByComparingTo("1200");
        assertThat(total(new TermDepositRepricingSource(this.named).positions(all))).isEqualByComparingTo("1000");
        assertThat(total(new DealRepricingSource(this.named).positions(all))).as("settled deals only").isEqualByComparingTo("4000");
    }

    @Test
    void openingBalancesAreTheLiquidAccountsOfTheScope() {
        final TreasuryAccountRepository accounts = mock(TreasuryAccountRepository.class);
        final TreasuryBalanceReader balances = mock(TreasuryBalanceReader.class);
        final List<TreasuryAccount> active = List.of(account(1L, TreasuryAccountType.BANK, "UGX", 1L),
                account(2L, TreasuryAccountType.VAULT, "UGX", 2L), account(3L, TreasuryAccountType.BANK, "USD", 1L));
        when(accounts.findByStatusOrderByIdAsc(any())).thenReturn(active);
        when(balances.glBalances(any(), any())).thenReturn(Map.of(1L, BigDecimal.TEN));
        final LadderContext all = LadderFixtures.context(Assumptions.NONE);
        final LadderContext branch = new LadderContext(all.asOf(), "UGX", 2L, all.buckets(), Assumptions.NONE, 2);
        final OpeningLadderSource opening = new OpeningLadderSource(accounts, balances);
        assertThat(opening.flows(all)).extracting(LadderFlow::amount).containsExactly(BigDecimal.TEN, BigDecimal.ZERO);
        assertThat(opening.flows(branch)).extracting(LadderFlow::productId).containsExactly(2L);
        final TreasuryAccountRepricingSource repricing = new TreasuryAccountRepricingSource(accounts, balances);
        assertThat(total(repricing.positions(all))).isEqualByComparingTo("10");
        assertThat(repricing.positions(branch)).hasSize(1);
    }

    private static TreasuryAccount account(final long id, final TreasuryAccountType type, final String currency, final long office) {
        final TreasuryAccount account = mock(TreasuryAccount.class);
        when(account.getId()).thenReturn(id);
        when(account.getCode()).thenReturn("T" + id);
        when(account.getAccountType()).thenReturn(type);
        when(account.getCurrencyCode()).thenReturn(currency);
        when(account.getOfficeId()).thenReturn(office);
        return account;
    }

    private static List<String> amounts(final List<LadderFlow> flows) {
        final List<String> found = new ArrayList<>();
        for (final LadderFlow flow : flows) {
            if (flow.amount().signum() != 0 && !flow.lineCode().startsWith("LOAN_INTEREST")) {
                found.add(flow.lineCode() + " " + flow.date() + " " + flow.amount().stripTrailingZeros().toPlainString());
            }
        }
        return found;
    }

    private static BigDecimal sum(final List<LadderFlow> flows) {
        return flows.stream().map(LadderFlow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal total(final List<RepricingPosition> positions) {
        return positions.stream().map(RepricingPosition::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static JdbcTemplate database() {
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("treasury-schema.sql")).execute(source);
        return new JdbcTemplate(source);
    }
}
