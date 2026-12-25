/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.serialization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.treasury.deal.DayCount;
import org.apache.fineract.treasury.deal.DealClassification;
import org.apache.fineract.treasury.deal.InstrumentKind;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyType;
import org.apache.fineract.treasury.serialization.TreasuryDealDataValidator.ActionRequest;
import org.apache.fineract.treasury.serialization.TreasuryDealDataValidator.Request;
import org.apache.fineract.treasury.serialization.TreasuryDealDataValidator.Terms;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What the deal, deal type and counterparty requests may hold. */
class TreasuryDealRequestRulesTest {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 18);
    private static final String DEAL = """
            {"dealTypeId": 1, "counterpartyId": 2, "settlementAccountId": 3, "tradeDate": "2026-07-18", "valueDate": "2026-07-19",
             "maturityDate": "2026-10-16", "amount": 500, "rate": 12}""";
    private static final String BANK = "{\"name\": \"Bank\", \"shortCode\": \"b-1\", \"counterpartyType\": \"bank\"}";
    private static final String TYPE = "{\"code\": \"mm\", \"name\": \"Placement\", \"instrumentKind\": \"borrowing\"}";

    private final TreasuryDealDataValidator validator = new TreasuryDealDataValidator(new FromJsonHelper());

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "[]", "5" })
    void aBodyMustBeAnObject(final String body) {
        assertThatThrownBy(() -> this.validator.validateDeal(body, true)).isInstanceOf(InvalidJsonException.class);
        assertThatThrownBy(() -> this.validator.validateCounterparty(body, true)).isInstanceOf(InvalidJsonException.class);
    }

    @Test
    void unknownFieldsAreRefused() {
        assertThatThrownBy(() -> this.validator.validateDeal("{\"principal\": 5}", false))
                .isInstanceOf(UnsupportedParameterException.class);
    }

    @Nested
    class Deals {

        @Test
        void aDealIsReadWithItsCodesInUpperCase() {
            final Request request = validator.validateDeal(with(DEAL, """
                    "dayCount": "act_act", "frequency": 2, "amortising": true, "classification": "fvoci", "isin": "ug0000001234",
                    "cleanPrice": 98.5, "fees": 0, "issueDate": "2026-01-01", "externalReference": " MM-1 ", "notes": " " """), true);

            assertThat(request.<Long>get("dealTypeId")).isEqualTo(1L);
            assertThat(request.<LocalDate>get("tradeDate")).isEqualTo(DAY);
            assertThat(request.<LocalDate>get("issueDate")).isEqualTo("2026-01-01");
            assertThat(request.<BigDecimal>get("cleanPrice")).isEqualByComparingTo("98.5");
            assertThat(request.<DayCount>get("dayCount")).isEqualTo(DayCount.ACT_ACT);
            assertThat(request.<Integer>get("frequency")).isEqualTo(2);
            assertThat(request.<Boolean>get("amortising")).isTrue();
            assertThat(request.<DealClassification>get("classification")).isEqualTo(DealClassification.FVOCI);
            assertThat(request.<String>get("isin")).isEqualTo("UG0000001234");
            assertThat(request.<String>get("externalReference")).isEqualTo("MM-1");
            assertThat(request.has("notes")).isTrue();
            assertThat(request.<String>get("notes")).isNull();
        }

        @Test
        void aNewDealNeedsItsTerms() {
            assertThat(refusedFields(() -> validator.validateDeal("{}", true))).containsExactlyInAnyOrder("dealTypeId", "counterpartyId",
                    "settlementAccountId", "tradeDate", "valueDate", "maturityDate", "amount", "rate");
        }

        @Test
        void anEditTakesAnyFieldAloneButClearsNoTerm() {
            assertThat(validator.validateDeal("{\"rate\": 0}", false).parametersPassed()).containsExactly("rate");
            assertThat(validator.validateDeal("{\"issueDate\": null}", false).has("issueDate")).isTrue();
            assertThat(refusedFields(() -> validator.validateDeal(
                    "{\"dealTypeId\": null, \"counterpartyId\": 0, \"valueDate\": null, \"amount\": null, \"rate\": null}", false)))
                    .containsExactlyInAnyOrder("dealTypeId", "counterpartyId", "valueDate", "amount", "rate");
            assertThatThrownBy(() -> validator.validateDeal("{}", false)).isInstanceOf(PlatformApiDataValidationException.class);
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = { "amount|0", "amount|-1", "amount|\"many\"", "amount|{}", "rate|-0.1", "cleanPrice|0",
                "fees|-1", "dayCount|\"ACT_364\"", "frequency|3", "classification|\"HTM\"", "isin|\"UG123\"", "valueDate|\"19/07/2026\"",
                "maturityDate|\"2026-02-30\"" })
        void aWrongValueIsRefusedForItsField(final String field, final String value) {
            assertThat(refusedFields(() -> validator.validateDeal("{\"" + field + "\": " + value + "}", false))).containsExactly(field);
        }

        @Test
        void textIsLimitedToItsColumn() {
            assertThat(refusedFields(() -> validator
                    .validateDeal("{\"externalReference\": \"" + "x".repeat(101) + "\", \"notes\": \"" + "x".repeat(1001) + "\"}", false)))
                    .containsExactlyInAnyOrder("externalReference", "notes");
            assertThatCode(() -> validator
                    .validateDeal("{\"externalReference\": \"" + "x".repeat(100) + "\", \"notes\": \"" + "x".repeat(1000) + "\"}", false))
                    .doesNotThrowAnyException();
        }

        @Test
        void datesFollowTheFormatSent() {
            assertThat(validator.validateDeal("{\"valueDate\": \"19 July 2026\", \"dateFormat\": \"dd MMMM yyyy\"}", false)
                    .<LocalDate>get("valueDate")).isEqualTo("2026-07-19");
            assertThat(
                    refusedFields(() -> validator.validateDeal("{\"valueDate\": \"2026-07-19\", \"dateFormat\": \"dd MMMM yyyy\"}", false)))
                    .containsExactly("valueDate");
            assertThat(refusedFields(() -> validator.validateDeal("{\"valueDate\": \"2026-07-19\", \"dateFormat\": \"nonsense\"}", false)))
                    .containsExactly("valueDate");
        }
    }

    @Nested
    class InstrumentTerms {

        @Test
        void soundTermsPass() {
            assertThat(codes(terms(InstrumentKind.MONEY_MARKET_PLACEMENT, null, null, 0, false))).isEmpty();
            assertThat(codes(terms(InstrumentKind.TREASURY_BILL, null, null, 0, false))).isEmpty();
            assertThat(codes(terms(InstrumentKind.GOVERNMENT_BOND, "98", null, 2, false))).isEmpty();
            assertThat(codes(terms(InstrumentKind.GOVERNMENT_BOND, "98", DAY, 2, false))).isEmpty();
            assertThat(codes(terms(InstrumentKind.BORROWING, null, null, 12, true))).isEmpty();
        }

        @Test
        void datesAreInOrder() {
            assertThat(codes(new Terms(InstrumentKind.BORROWING, DAY, DAY.minusDays(1), DAY.minusDays(1), null, BigDecimal.TEN,
                    BigDecimal.ONE, null, 0, false))).containsExactly("valueDate.before.tradeDate", "maturityDate.not.after.valueDate");
        }

        @Test
        void aPriceAndAnIssueDateAreForBonds() {
            assertThat(codes(terms(InstrumentKind.TREASURY_BILL, "98", DAY, 0, false))).containsExactly("cleanPrice.only.for.bonds",
                    "issueDate.only.for.bonds");
        }

        @Test
        void aBillPaysOnce() {
            assertThat(codes(terms(InstrumentKind.TREASURY_BILL, null, null, 2, false)))
                    .containsExactly("frequency.not.for.treasury.bills");
        }

        @Test
        void aBondNeedsAPriceAndCouponsAndIsIssuedBeforeItIsBought() {
            assertThat(codes(terms(InstrumentKind.GOVERNMENT_BOND, null, DAY.plusDays(1), 0, false)))
                    .containsExactly("cleanPrice.required.for.bonds", "frequency.coupon.frequency.required", "issueDate.after.valueDate");
        }

        @Test
        void onlyABorrowingPaidInPeriodsAmortises() {
            assertThat(codes(terms(InstrumentKind.FIXED_DEPOSIT_PLACED, null, null, 12, true)))
                    .containsExactly("amortising.only.for.borrowings");
            assertThat(codes(terms(InstrumentKind.CREDIT_LINE_DRAWDOWN, null, null, 0, true)))
                    .containsExactly("amortising.needs.a.frequency");
        }

        private static Terms terms(final InstrumentKind kind, final String price, final LocalDate issued, final int frequency,
                final boolean amortising) {
            return new Terms(kind, DAY, DAY, DAY.plusDays(91), issued, BigDecimal.TEN, BigDecimal.ONE,
                    price == null ? null : new BigDecimal(price), frequency, amortising);
        }

        /** Field and code of each error; none when the terms pass. */
        private static List<String> codes(final Terms terms) {
            final PlatformApiDataValidationException refused = catchThrowableOfType(PlatformApiDataValidationException.class,
                    () -> TreasuryDealDataValidator.validateTerms(terms));
            return refused == null ? List.of()
                    : refused.getErrors().stream().map(e -> e.getUserMessageGlobalisationCode().split("\\.", 4)[3]).toList();
        }
    }

    @Nested
    class Steps {

        @Test
        void aStepNeedsNoBody() {
            assertThat(validator.validateAction(null)).isEqualTo(new ActionRequest(null, null, null));
            assertThat(validator.validateAction("{\"confirmationReference\": \"MT320\", \"reason\": \"r\", \"note\": \"n\"}"))
                    .isEqualTo(new ActionRequest("MT320", "r", "n"));
            assertThat(refusedFields(() -> validator.validateAction("{\"confirmationReference\": \"" + "x".repeat(101)
                    + "\", \"reason\": \"" + "x".repeat(501) + "\", \"note\": \"" + "x".repeat(1001) + "\"}")))
                    .containsExactlyInAnyOrder("confirmationReference", "reason", "note");
        }

        @Test
        void settlingACashFlow() {
            assertThat(validator.validateSettleCashflow("{\"cashflowId\": 4}"))
                    .isEqualTo(new TreasuryDealDataValidator.SettleCashflowRequest(4L, null, null, null));
            assertThat(validator.validateSettleCashflow("{\"cashflowId\": 4, \"amount\": 5, \"transactionDate\": \"2026-07-18\"}")
                    .transactionDate()).isEqualTo(DAY);
            assertThat(refusedFields(() -> validator.validateSettleCashflow("{\"amount\": 0}"))).containsExactlyInAnyOrder("cashflowId",
                    "amount");
        }

        @Test
        void endingADealEarly() {
            final TreasuryDealDataValidator.TerminateRequest request = validator
                    .validateTerminate("{\"proceeds\": 0, \"breakCost\": 2, \"reason\": \"Liquidity\"}");
            assertThat(request.proceeds()).isZero();
            assertThat(request.breakCost()).isEqualByComparingTo("2");
            assertThat(request.transactionDate()).isNull();
            assertThat(refusedFields(() -> validator.validateTerminate("{\"breakCost\": -1}"))).containsExactlyInAnyOrder("proceeds",
                    "breakCost", "reason");
        }

        @Test
        void rollingADealOver() {
            final TreasuryDealDataValidator.RolloverRequest request = validator
                    .validateRollover("{\"rate\": 0, \"maturityDate\": \"2026-07-18\"}");
            assertThat(request.maturityDate()).isEqualTo(DAY);
            assertThat(request.capitaliseInterest()).isFalse();
            assertThat(request.rolloverPreApproved()).isFalse();
            assertThat(validator
                    .validateRollover(
                            "{\"rate\": 1, \"maturityDate\": \"2026-07-18\", \"capitaliseInterest\": true, \"rolloverPreApproved\": true}")
                    .capitaliseInterest()).isTrue();
            assertThat(refusedFields(() -> validator.validateRollover("{\"rate\": -1}"))).containsExactlyInAnyOrder("rate", "maturityDate");
        }
    }

    @Nested
    class Counterparties {

        @Test
        void aNewCounterpartyNeedsANameACodeAndAType() {
            assertThat(refusedFields(() -> validator.validateCounterparty("{}", true))).containsExactlyInAnyOrder("name", "shortCode",
                    "counterpartyType");
            assertThat(validator.validateCounterparty(BANK, true).<TreasuryCounterpartyType>get("counterpartyType"))
                    .isEqualTo(TreasuryCounterpartyType.BANK);
            assertThat(validator.validateCounterparty(BANK, true).<String>get("shortCode")).isEqualTo("B-1");
        }

        @Test
        void aLimitNeedsItsCurrency() {
            assertThat(refusedFields(() -> validator.validateCounterparty(with(BANK, "\"exposureLimit\": 5"), true)))
                    .containsExactly("limitCurrencyCode");
            assertThatCode(() -> validator.validateCounterparty("{\"exposureLimit\": 5}", false)).as("the currency may be stored already")
                    .doesNotThrowAnyException();
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = { "shortCode|\"NEW\"", "name|\" \"", "counterpartyType|\"SHOP\"", "ratingCodeValueId|0",
                "exposureLimit|-1", "limitCurrencyCode|\"UG\"", "warningPercent|0", "warningPercent|100.01" })
        void aWrongValueIsRefusedForItsField(final String field, final String value) {
            assertThat(refusedFields(() -> validator.validateCounterparty("{\"" + field + "\": " + value + "}", false)))
                    .containsExactly(field);
        }

        @Test
        void aWarningAtTheLimitItselfIsAllowed() {
            assertThat(validator.validateCounterparty("{\"warningPercent\": 100}", false).<BigDecimal>get("warningPercent"))
                    .isEqualByComparingTo("100");
            assertThatThrownBy(() -> validator.validateCounterparty("{}", false)).isInstanceOf(PlatformApiDataValidationException.class);
        }
    }

    @Nested
    class DealTypes {

        @Test
        void aNewTypeNeedsACodeANameAndAKind() {
            assertThat(refusedFields(() -> validator.validateDealType("{}", true))).containsExactlyInAnyOrder("code", "name",
                    "instrumentKind");
            assertThat(validator.validateDealType(TYPE, true).<InstrumentKind>get("instrumentKind")).isEqualTo(InstrumentKind.BORROWING);
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = { "code|\"NEW\"", "instrumentKind|\"BORROWING\"", "name|null", "interestMethod|\"FLAT\"",
                "defaultDayCount|\"ACT\"", "defaultFrequency|6", "feeMethod|\"LATER\"", "amortisationMethod|\"NONE\"",
                "principalGlAccountId|0", "eclAllowanceGlAccountId|-1" })
        void aWrongValueIsRefusedForItsField(final String field, final String value) {
            assertThat(refusedFields(() -> validator.validateDealType("{\"" + field + "\": " + value + "}", false))).containsExactly(field);
        }

        @Test
        void aChangeNeedsAField() {
            assertThatThrownBy(() -> validator.validateDealType("{}", false)).isInstanceOf(PlatformApiDataValidationException.class);
        }
    }

    private static String with(final String object, final String more) {
        return object.substring(0, object.lastIndexOf('}')) + ", " + more + "}";
    }

    private static List<String> refusedFields(final ThrowingCallable action) {
        final PlatformApiDataValidationException refused = catchThrowableOfType(PlatformApiDataValidationException.class, action);
        assertThat(refused).as("refused").isNotNull();
        return refused.getErrors().stream().map(e -> e.getParameterName()).distinct().toList();
    }
}
