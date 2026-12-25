/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import static org.apache.fineract.treasury.service.StoredEntities.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.treasury.data.TreasuryDealTypeData;
import org.apache.fineract.treasury.deal.AmortisationMethod;
import org.apache.fineract.treasury.deal.DayCount;
import org.apache.fineract.treasury.deal.DealDirection;
import org.apache.fineract.treasury.deal.DealStatus;
import org.apache.fineract.treasury.deal.FeeMethod;
import org.apache.fineract.treasury.deal.InterestMethod;
import org.apache.fineract.treasury.domain.TreasuryDealRepository;
import org.apache.fineract.treasury.domain.TreasuryDealType;
import org.apache.fineract.treasury.domain.TreasuryDealTypeRepository;
import org.apache.fineract.treasury.serialization.TreasuryDealDataValidator;
import org.apache.fineract.treasury.service.TreasuryReferenceDataLookup.GlAccountInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Deal types created and changed. The first digit of a GL account id is its type: 1 asset to 5 expense. */
class TreasuryDealTypeWriteTest {

    private static final String BOND = """
            {"code": "bond", "name": "Bond", "instrumentKind": "government_bond", "principalGlAccountId": 11,
             "interestReceivableGlAccountId": 12, "interestIncomeGlAccountId": 41, "premiumGlAccountId": 13, "discountGlAccountId": 14}""";
    private static final String BORROWING = """
            {"code": "loan", "name": "Loan", "instrumentKind": "borrowing", "principalGlAccountId": 21,
             "interestPayableGlAccountId": 22, "interestExpenseGlAccountId": 51}""";

    /** The accounts that only some deal types have, each with an id of the right type. */
    private static final Map<String, Function<TreasuryDealType, Long>> OPTIONAL_ACCOUNTS = optionalAccounts();

    private final FromJsonHelper json = new FromJsonHelper();
    private final TreasuryDealTypeRepository repository = mock(TreasuryDealTypeRepository.class);
    private final TreasuryDealRepository deals = mock(TreasuryDealRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasuryDealTypeService service = new TreasuryDealTypeService(new TreasuryDealDataValidator(this.json), this.repository,
            this.deals, this.lookup);
    private List<TreasuryDealType> stored;

    @BeforeEach
    void setUp() {
        this.stored = StoredEntities.keep(this.repository);
        when(this.lookup.findGlAccount(anyLong())).thenAnswer(call -> {
            final long id = call.getArgument(0);
            return id > 99 ? Optional.empty() : Optional.of(new GlAccountInfo(id, (int) (id / 10), 1, id == 19));
        });
    }

    @Test
    void theKindSetsTheDirectionTheInterestMethodAndTheDefaults() {
        final TreasuryDealType bond = create(BOND);
        assertThat(bond.getCode()).isEqualTo("BOND");
        assertThat(bond.getDirection()).isEqualTo(DealDirection.ASSET);
        assertThat(bond.getInterestMethod()).isEqualTo(InterestMethod.COUPON);
        assertThat(bond.getDefaultDayCount()).isEqualTo(DayCount.ACT_365);
        assertThat(bond.getDefaultFrequency()).isEqualTo(2);
        assertThat(bond.isActive()).isTrue();

        final TreasuryDealType loan = create(BORROWING.replace("\"code\"", """
                "interestMethod": "simple", "defaultDayCount": "act_360", "defaultFrequency": 12, "active": false, "code\""""));
        assertThat(loan.getDirection()).isEqualTo(DealDirection.LIABILITY);
        assertThat(loan.getDefaultDayCount()).isEqualTo(DayCount.ACT_360);
        assertThat(loan.getDefaultFrequency()).isEqualTo(12);
        assertThat(loan.isActive()).isFalse();
        assertThat(create(BORROWING).getDefaultFrequency()).isZero();
    }

    @Test
    void aCodeIsUsedOnce() {
        when(this.repository.existsByCode("BOND")).thenReturn(true);

        assertRefused("deal.type.duplicate.code", () -> this.service.create(command(BOND)));
    }

    @Test
    void anotherInterestMethodThanTheKindsIsRefused() {
        assertRefused("deal.type.interest.method.mismatch",
                () -> this.service.create(command(BOND.replace("\"name\"", "\"interestMethod\": \"SIMPLE\", \"name\""))));
    }

    @Test
    void aTypeWithoutItsAccountsIsNotSaved() {
        assertRefused("deal.type.gl.account.required",
                () -> this.service.create(command(BOND.replace("\"premiumGlAccountId\": 13, ", ""))));
        assertRefused("deal.type.gl.account.not.found", () -> this.service.create(command(BOND.replace(": 11", ": 111"))));
        assertRefused("deal.type.gl.account.wrong.type", () -> this.service.create(command(BOND.replace(": 11", ": 19"))));
        assertThat(this.stored).isEmpty();
    }

    @Test
    void amortisedFeesNeedTheDeferredFeeAndFeeExpenseAccounts() {
        create(BOND);

        assertRefused("deal.type.gl.account.required", () -> update("{\"feeMethod\": \"amortise\", \"feeExpenseGlAccountId\": 52}"));
        this.stored.getFirst().setFeeMethod(FeeMethod.EXPENSE_IMMEDIATELY);
        assertThat(update("{\"feeMethod\": \"amortise\", \"feeExpenseGlAccountId\": 53, \"deferredFeeGlAccountId\": 15}"))
                .containsOnlyKeys("feeMethod", "feeExpenseGlAccountId", "deferredFeeGlAccountId");
    }

    @Test
    void onlyWhatDiffersIsAChange() {
        final TreasuryDealType bond = create(BOND);

        assertThat(update("""
                {"name": "Bond", "defaultDayCount": "ACT_365", "defaultFrequency": 2, "active": true, "principalGlAccountId": 11,
                 "feeMethod": "expense_immediately", "amortisationMethod": "effective_interest", "interestMethod": "coupon"}"""))
                .isNullOrEmpty();
        assertThat(update("{\"defaultDayCount\": null, \"defaultFrequency\": null, \"active\": null, \"feeMethod\": null}"))
                .isNullOrEmpty();
        verify(this.repository, never()).saveAndFlush(any());

        assertThat(update("""
                {"name": "Long bond", "defaultDayCount": "act_act", "defaultFrequency": 4, "active": false,
                 "amortisationMethod": "straight_line"}""")).containsOnlyKeys("name", "defaultDayCount", "defaultFrequency", "active",
                "amortisationMethod");
        assertThat(bond.getName()).isEqualTo("Long bond");
        assertThat(bond.getDefaultDayCount()).isEqualTo(DayCount.ACT_ACT);
        assertThat(bond.getDefaultFrequency()).isEqualTo(4);
        assertThat(bond.isActive()).isFalse();
        assertThat(bond.getAmortisationMethod()).isEqualTo(AmortisationMethod.STRAIGHT_LINE);
    }

    @Test
    void eachOptionalAccountIsKeptInItsOwnField() {
        final TreasuryDealType bond = create(BOND);

        OPTIONAL_ACCOUNTS.forEach((parameter, field) -> {
            final long id = accountFor(parameter);
            assertThat(update("{\"" + parameter + "\": " + id + "}")).as(parameter).containsOnlyKeys(parameter);
            assertThat(field.apply(bond)).as(parameter).isEqualTo(id);
            assertThat(OPTIONAL_ACCOUNTS.values().stream().filter(other -> Long.valueOf(id).equals(other.apply(bond)))).as(parameter)
                    .hasSize(1);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = { "principalGlAccountId", "interestReceivableGlAccountId", "premiumGlAccountId", "discountGlAccountId" })
    void anAccountThatHoldsTheBalanceOfOpenDealsStays(final String parameter) {
        create(BOND);
        settledDeals(1);

        assertRefused("deal.type.gl.account.in.use", () -> update("{\"" + parameter + "\": 18}"));
        verify(this.repository, never()).saveAndFlush(any());
        settledDeals(0);
        this.stored.clear();
        create(BOND);
        assertThat(this.service.update(2L, command("{\"" + parameter + "\": 18}")).getChanges()).containsOnlyKeys(parameter);
    }

    @ParameterizedTest
    @CsvSource({ "principalGlAccountId, 28", "interestPayableGlAccountId, 28" })
    void theSameHoldsForBorrowings(final String parameter, final long other) {
        create(BORROWING);
        settledDeals(1);

        assertRefused("deal.type.gl.account.in.use", () -> update("{\"" + parameter + "\": " + other + "}"));
    }

    @ParameterizedTest
    @CsvSource({ "fairValueAdjustmentGlAccountId, 15", "fairValueReserveGlAccountId, 31", "eclAllowanceGlAccountId, 16",
            "deferredFeeGlAccountId, 17" })
    void aMissingBalanceAccountCanBeAddedWhileDealsAreOpenButNotTakenAway(final String parameter, final long account) {
        create(BOND);
        settledDeals(1);

        assertThat(update("{\"" + parameter + "\": " + account + "}")).containsOnlyKeys(parameter);
        assertRefused("deal.type.gl.account.in.use", () -> update("{\"" + parameter + "\": null}"));
    }

    @Test
    void incomeAndExpenseAccountsCanChangeWhileDealsAreOpen() {
        create(BOND);
        settledDeals(1);

        assertThat(update("{\"interestIncomeGlAccountId\": 48, \"name\": \"Bond 2\"}")).containsOnlyKeys("interestIncomeGlAccountId",
                "name");
        assertThat(update("{\"interestIncomeGlAccountId\": 49}")).containsOnlyKeys("interestIncomeGlAccountId");
    }

    @Test
    void typesAreRead() {
        final TreasuryDealType bond = create(BOND);
        when(this.repository.findAllByOrderByCodeAsc()).thenReturn(List.of(bond));

        assertThat(this.service.retrieveAll()).extracting(TreasuryDealTypeData::code).containsExactly("BOND");
        assertThat(this.service.retrieveOne(1L)).isEqualTo(TreasuryDealTypeData.from(bond));
        assertRefused("deal.type.not.found", () -> this.service.retrieveOne(9L));
        assertRefused("deal.type.not.found", () -> this.service.update(9L, command("{\"name\": \"x\"}")));
    }

    private TreasuryDealType create(final String body) {
        final Long id = this.service.create(command(body)).getResourceId();
        clearInvocations(this.repository);
        return this.repository.findById(id).orElseThrow();
    }

    private Map<String, Object> update(final String body) {
        return this.service.update(1L, command(body)).getChanges();
    }

    private void settledDeals(final long count) {
        when(this.deals.countByDealTypeIdAndStatusIn(anyLong(), eq(List.of(DealStatus.SETTLED)))).thenReturn(count);
    }

    private static JsonCommand command(final String body) {
        return JsonCommand.from(body);
    }

    /** An id of the right type that no other optional account has. */
    private static long accountFor(final String parameter) {
        final int type = parameter.contains("Income") || parameter.contains("Gain") ? 4
                : parameter.contains("Expense") || parameter.contains("Loss") ? 5 : parameter.contains("Reserve") ? 3 : 1;
        return type * 10L + List.copyOf(OPTIONAL_ACCOUNTS.keySet()).indexOf(parameter) % 9;
    }

    private static Map<String, Function<TreasuryDealType, Long>> optionalAccounts() {
        final Map<String, Function<TreasuryDealType, Long>> accounts = new LinkedHashMap<>();
        accounts.put("feeIncomeGlAccountId", TreasuryDealType::getFeeIncomeGlAccountId);
        accounts.put("feeExpenseGlAccountId", TreasuryDealType::getFeeExpenseGlAccountId);
        accounts.put("deferredFeeGlAccountId", TreasuryDealType::getDeferredFeeGlAccountId);
        accounts.put("realisedGainGlAccountId", TreasuryDealType::getRealisedGainGlAccountId);
        accounts.put("realisedLossGlAccountId", TreasuryDealType::getRealisedLossGlAccountId);
        accounts.put("fairValueAdjustmentGlAccountId", TreasuryDealType::getFairValueAdjustmentGlAccountId);
        accounts.put("fairValueGainGlAccountId", TreasuryDealType::getFairValueGainGlAccountId);
        accounts.put("fairValueLossGlAccountId", TreasuryDealType::getFairValueLossGlAccountId);
        accounts.put("fairValueReserveGlAccountId", TreasuryDealType::getFairValueReserveGlAccountId);
        accounts.put("impairmentExpenseGlAccountId", TreasuryDealType::getImpairmentExpenseGlAccountId);
        accounts.put("eclAllowanceGlAccountId", TreasuryDealType::getEclAllowanceGlAccountId);
        return accounts;
    }
}
