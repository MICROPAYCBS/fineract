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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryDealPreviewData;
import org.apache.fineract.treasury.deal.DayCount;
import org.apache.fineract.treasury.deal.DealClassification;
import org.apache.fineract.treasury.deal.DealStatus;
import org.apache.fineract.treasury.deal.FeeMethod;
import org.apache.fineract.treasury.deal.InstrumentKind;
import org.apache.fineract.treasury.deal.LimitCheck;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountStatus;
import org.apache.fineract.treasury.domain.TreasuryCounterparty;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyStatus;
import org.apache.fineract.treasury.domain.TreasuryDeal;
import org.apache.fineract.treasury.domain.TreasuryDealCashflowRepository;
import org.apache.fineract.treasury.domain.TreasuryDealEvent;
import org.apache.fineract.treasury.domain.TreasuryDealEventRepository;
import org.apache.fineract.treasury.domain.TreasuryDealEventType;
import org.apache.fineract.treasury.domain.TreasuryDealRepository;
import org.apache.fineract.treasury.domain.TreasuryDealType;
import org.apache.fineract.treasury.domain.TreasuryEventType;
import org.apache.fineract.treasury.domain.TreasurySetting;
import org.apache.fineract.treasury.exception.TreasuryAccountNotFoundException;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.serialization.TreasuryDealDataValidator;
import org.apache.fineract.treasury.service.TreasuryPostingPlanner.Leg;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class TreasuryDealWriteServiceTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 10, 16);
    private static final long CAPTURER = 1L;
    private static final long APPROVER = 2L;
    private static final long CONFIRMER = 3L;
    private static final long SETTLER = 4L;

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryDealRepository dealRepository = mock(TreasuryDealRepository.class);
    private final TreasuryAccountRepository accountRepository = mock(TreasuryAccountRepository.class);
    private final TreasuryDealTypeService dealTypeService = mock(TreasuryDealTypeService.class);
    private final TreasuryCounterpartyService counterpartyService = mock(TreasuryCounterpartyService.class);
    private final TreasurySettingService settingService = mock(TreasurySettingService.class);
    private final TreasuryBalanceReader balanceReader = mock(TreasuryBalanceReader.class);
    private final TreasuryJournalPoster journalPoster = mock(TreasuryJournalPoster.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final AppUserRepository appUserRepository = mock(AppUserRepository.class);
    private final TreasuryDealCashflowRepository cashflowRepository = mock(TreasuryDealCashflowRepository.class);
    private final TreasuryDealEventRepository eventRepository = mock(TreasuryDealEventRepository.class);
    private final TreasuryLimitEngine limitEngine = mock(TreasuryLimitEngine.class);
    private final TreasuryDealWriteService service = new TreasuryDealWriteService(this.actor,
            new TreasuryDealDataValidator(new FromJsonHelper()), this.dealRepository, this.cashflowRepository, this.eventRepository,
            this.accountRepository, this.dealTypeService, this.counterpartyService, this.settingService, this.balanceReader,
            this.journalPoster, this.lookup, this.appUserRepository, this.limitEngine);
    private final TreasuryDealType type = new TreasuryDealType();
    private final TreasuryAccount account = new TreasuryAccount();
    private final TreasurySetting setting = new TreasurySetting();
    private final TreasuryCounterparty counterparty = new TreasuryCounterparty();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", mock(FineractPlatformTenantConnection.class)));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
        this.type.setId(5L);
        this.type.setCode("MM-PLACEMENT");
        this.type.setInstrumentKind(InstrumentKind.MONEY_MARKET_PLACEMENT);
        this.type.setDefaultDayCount(DayCount.ACT_365);
        this.type.setPrincipalGlAccountId(20L);
        this.type.setFeeExpenseGlAccountId(24L);
        this.type.setActive(true);
        lenient().when(this.dealTypeService.find(5L)).thenReturn(this.type);
        this.counterparty.setId(7L);
        this.counterparty.setShortCode("STANBIC");
        this.counterparty.setExposureLimit(new BigDecimal("1000000000"));
        this.counterparty.setLimitCurrencyCode("UGX");
        this.counterparty.setWarningPercent(new BigDecimal("80"));
        this.counterparty.setStatus(TreasuryCounterpartyStatus.ACTIVE);
        lenient().when(this.counterpartyService.active(7L)).thenReturn(this.counterparty);
        lenient().when(this.counterpartyService.find(7L)).thenReturn(this.counterparty);
        this.account.setId(3L);
        this.account.setCode("VAULT");
        this.account.setGlAccountId(10L);
        this.account.setOfficeId(1L);
        this.account.setCurrencyCode("UGX");
        this.account.setStatus(TreasuryAccountStatus.ACTIVE);
        lenient().when(this.accountRepository.findById(3L)).thenReturn(Optional.of(this.account));
        lenient().when(this.settingService.settingsFor("UGX")).thenReturn(this.setting);
        lenient().when(this.lookup.decimalPlaces("UGX")).thenReturn(0);
        lenient().when(this.dealRepository.saveAndFlush(any())).thenAnswer(call -> {
            final TreasuryDeal deal = call.getArgument(0);
            if (deal.getId() == null) {
                deal.setId(40L);
            }
            return deal;
        });
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void captureWithinTheLimitPricesTheDeal() {
        limit(LimitCheck.Outcome.OK, "50.00");
        actAs(CAPTURER);

        final Map<String, Object> changes = this.service.capture(captureCommand()).getChanges();

        assertEquals("CAPTURED", changes.get("status"));
        assertEquals(new BigDecimal("500000000"), changes.get("consideration"));
    }

    @Test
    void captureAboveTheLimitIsRefusedWithoutReferral() {
        limit(LimitCheck.Outcome.EXCEEDED, "120.00");
        actAs(CAPTURER);

        assertCode("deal.limit.exceeded", () -> this.service.capture(captureCommand()));
        verify(this.dealRepository, never()).saveAndFlush(any());
    }

    @Test
    void captureAboveTheLimitIsFlaggedWithReferral() {
        this.setting.setAllowLimitReferral(true);
        limit(LimitCheck.Outcome.EXCEEDED, "120.00");
        actAs(CAPTURER);

        final Map<String, Object> changes = this.service.capture(captureCommand()).getChanges();

        assertEquals(Boolean.TRUE, changes.get("limitExceeded"));
        assertTrue(String.valueOf(changes.get("warning")).contains("over-limit approval"));
    }

    @Test
    void warningLevelIsReported() {
        limit(LimitCheck.Outcome.WARNING, "85.00");
        actAs(CAPTURER);

        assertTrue(String.valueOf(this.service.capture(captureCommand()).getChanges().get("warning")).contains("85.00%"));
    }

    @Test
    void previewPricesTheDealWithoutSavingAnything() {
        limit(LimitCheck.Outcome.EXCEEDED, "120.00");

        final TreasuryDealPreviewData preview = this.service.preview(captureCommand().json());

        assertEquals(new BigDecimal("500000000"), preview.consideration());
        assertEquals("UGX", preview.currencyCode());
        assertFalse(preview.cashflows().isEmpty());
        assertEquals("EXCEEDED", preview.limit().outcome());
        assertFalse(preview.limit().referralAllowed());
        verify(this.dealRepository, never()).saveAndFlush(any());
        verify(this.cashflowRepository, never()).save(any());
        verify(this.eventRepository, never()).save(any());
        verifyNoInteractions(this.limitEngine);
    }

    @Test
    void capturerCannotApprove() {
        deal(DealStatus.CAPTURED);
        actAs(CAPTURER);

        assertCode("deal.same.user", () -> this.service.approve(40L, JsonCommand.from("{}")));
    }

    @Test
    void lastEditorCannotApprove() {
        deal(DealStatus.CAPTURED).setLastEditedBy(APPROVER);
        actAs(APPROVER);

        assertCode("deal.same.user", () -> this.service.approve(40L, JsonCommand.from("{}")));
    }

    @Test
    void overLimitApprovalNeedsTheExtraPermission() {
        this.setting.setAllowLimitReferral(true);
        deal(DealStatus.CAPTURED);
        limit(LimitCheck.Outcome.EXCEEDED, "120.00");
        actAs(APPROVER);
        final AppUser approver = mock(AppUser.class);
        when(this.appUserRepository.findById(APPROVER)).thenReturn(Optional.of(approver));

        assertCode("deal.overlimit.approval.not.permitted", () -> this.service.approve(40L, JsonCommand.from("{}")));

        when(approver.hasAnyPermission("ALL_FUNCTIONS", "APPROVE_TREASURYDEAL_OVERLIMIT")).thenReturn(true);
        assertEquals("APPROVED", this.service.approve(40L, JsonCommand.from("{}")).getChanges().get("status"));
    }

    @Test
    void approverCannotConfirmAndConfirmationNeedsAReference() {
        deal(DealStatus.APPROVED).setApprovedBy(APPROVER);
        actAs(APPROVER);

        assertCode("deal.confirmation.reference.required", () -> this.service.confirm(40L, JsonCommand.from("{}")));
        assertCode("deal.same.user", () -> this.service.confirm(40L, JsonCommand.from("{\"confirmationReference\": \"SWIFT-300\"}")));
    }

    @Test
    void confirmerCannotSettle() {
        deal(DealStatus.CONFIRMED).setConfirmedBy(CONFIRMER);
        actAs(CONFIRMER);

        assertCode("deal.same.user", () -> this.service.settle(40L, JsonCommand.from("{}")));
    }

    @Test
    void settlementWaitsForTheValueDate() {
        deal(DealStatus.CONFIRMED).setValueDate(BUSINESS_DATE.plusDays(1));
        actAs(SETTLER);

        assertCode("deal.value.date.in.future", () -> this.service.settle(40L, JsonCommand.from("{}")));
    }

    @Test
    void settlementNeedsTheCash() {
        deal(DealStatus.CONFIRMED);
        when(this.balanceReader.glBalances(List.of(3L), null)).thenReturn(Map.of(3L, new BigDecimal("400000000")));
        actAs(SETTLER);

        assertCode("deal.insufficient.balance", () -> this.service.settle(40L, JsonCommand.from("{}")));
        verify(this.journalPoster, never()).post(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void settlementPostsOnTheValueDate() {
        final TreasuryDeal deal = deal(DealStatus.CONFIRMED);
        when(this.balanceReader.glBalances(List.of(3L), null)).thenReturn(Map.of(3L, new BigDecimal("600000000")));
        when(this.journalPoster.post(any(), any(), any(), any(), any(), any(), any())).thenReturn("TR-DS-40");
        actAs(SETTLER);

        this.service.settle(40L, JsonCommand.from("{}"));

        verify(this.journalPoster).post(eq(TreasuryEventType.DEAL_SETTLEMENT), eq(40L), eq("UGX"), eq(BUSINESS_DATE), anyString(), any(),
                any());
        assertEquals(DealStatus.SETTLED, deal.getStatus());
        assertEquals("TR-DS-40", deal.getSettlementTransactionId());
        assertEquals(SETTLER, deal.getSettledBy());
    }

    @Test
    void settledDealCannotBeCancelled() {
        deal(DealStatus.SETTLED);

        assertCode("deal.cannot.cancel", () -> this.service.cancel(40L, JsonCommand.from("{\"reason\": \"x\"}")));
    }

    @Test
    void rejectionNeedsAReason() {
        deal(DealStatus.CAPTURED);
        actAs(APPROVER);

        assertCode("deal.reason.required", () -> this.service.reject(40L, JsonCommand.from("{}")));
        assertEquals("REJECTED",
                this.service.reject(40L, JsonCommand.from("{\"reason\": \"Rate off market\"}")).getChanges().get("status"));
    }

    @Test
    void anEditPricesTheDealAgainAndReplacesItsCashFlows() {
        final TreasuryDeal deal = deal(DealStatus.CAPTURED);
        limit(LimitCheck.Outcome.OK, "60.00");
        actAs(APPROVER);

        final Map<String, Object> changes = this.service.update(40L, JsonCommand.from("""
                {"amount": 600000000, "rate": 11.5, "fees": 25000, "dayCount": "ACT_360", "frequency": 4, "amortising": false,
                 "classification": "AMORTISED_COST", "rolloverPreApproved": true, "externalReference": "MM-77", "notes": "Repriced",
                 "maturityDate": "2027-04-16", "dealTypeId": 5, "counterpartyId": 7, "settlementAccountId": 3,
                 "tradeDate": "2026-10-15", "valueDate": "2026-10-16"}""")).getChanges();

        assertEquals(new BigDecimal("600000000"), changes.get("consideration"));
        assertEquals(new BigDecimal("600000000"), deal.getExposureAmount());
        assertEquals(DayCount.ACT_360, deal.getDayCount());
        assertEquals(4, deal.getFrequency());
        assertEquals(new BigDecimal("25000"), deal.getFees());
        assertEquals("MM-77", deal.getExternalReference());
        assertEquals("Repriced", deal.getNotes());
        assertTrue(deal.isRolloverPreApproved());
        assertEquals(APPROVER, deal.getLastEditedBy());
        assertEquals(CAPTURER, deal.getCapturedBy(), "an edit does not change who captured the deal");
        final InOrder order = inOrder(this.cashflowRepository);
        order.verify(this.cashflowRepository).deleteByDealId(40L);
        // two quarters of interest and the principal
        order.verify(this.cashflowRepository, times(3)).save(any());
        verifyEvent(TreasuryDealEventType.UPDATED);
    }

    @Test
    void anEditKeepsWhatItDoesNotSendAndClearsWhatItSendsEmpty() {
        final TreasuryDeal deal = deal(DealStatus.CAPTURED);
        deal.setFees(new BigDecimal("5000"));
        deal.setNotes("Old note");
        deal.setFrequency(4);
        deal.setDayCount(DayCount.ACT_360);
        limit(LimitCheck.Outcome.OK, "50.00");
        actAs(CAPTURER);

        this.service.update(40L, JsonCommand.from("{\"rate\": 10}"));
        assertEquals(new BigDecimal("5000"), deal.getFees());
        assertEquals("Old note", deal.getNotes());
        assertEquals(4, deal.getFrequency());
        assertEquals(DayCount.ACT_360, deal.getDayCount());

        this.service.update(40L, JsonCommand.from("{\"fees\": null, \"notes\": null, \"dayCount\": null, \"frequency\": null,"
                + " \"amortising\": null, \"classification\": null, \"rolloverPreApproved\": null}"));
        assertEquals(BigDecimal.ZERO, deal.getFees());
        assertNull(deal.getNotes());
        assertEquals(DayCount.ACT_365, deal.getDayCount(), "the deal type's day count");
        assertEquals(4, deal.getFrequency());
        assertEquals(DealClassification.AMORTISED_COST, deal.getClassification());
    }

    @Test
    void onlyACapturedDealIsEditedApprovedOrRejected() {
        for (final DealStatus status : List.of(DealStatus.APPROVED, DealStatus.CONFIRMED, DealStatus.SETTLED, DealStatus.REJECTED)) {
            deal(status);
            assertCode("deal.invalid.status", () -> this.service.update(40L, JsonCommand.from("{\"rate\": 10}")));
            assertCode("deal.invalid.status", () -> this.service.approve(40L, JsonCommand.from("{}")));
            assertCode("deal.invalid.status", () -> this.service.reject(40L, JsonCommand.from("{\"reason\": \"x\"}")));
        }
        deal(DealStatus.CAPTURED);
        assertCode("deal.invalid.status", () -> this.service.confirm(40L, JsonCommand.from("{\"confirmationReference\": \"S\"}")));
        assertCode("deal.invalid.status", () -> this.service.settle(40L, JsonCommand.from("{}")));
        verify(this.dealRepository, never()).saveAndFlush(any());
    }

    @Test
    void anUnknownDealIsReported() {
        assertCode("deal.not.found", () -> this.service.approve(99L, JsonCommand.from("{}")));
    }

    @Test
    void aNewDealTakesTheFrequencyOfItsTypeUnlessItGivesOne() {
        this.type.setDefaultFrequency(4);
        limit(LimitCheck.Outcome.OK, "50.00");
        actAs(CAPTURER);

        this.service.capture(captureCommand());
        this.service.capture(capture(", \"frequency\": null"));
        this.service.capture(capture(", \"frequency\": 12"));

        final ArgumentCaptor<TreasuryDeal> saved = ArgumentCaptor.forClass(TreasuryDeal.class);
        verify(this.dealRepository, times(3)).saveAndFlush(saved.capture());
        assertEquals(List.of(4, 4, 12), saved.getAllValues().stream().map(TreasuryDeal::getFrequency).toList());
    }

    @Test
    void aBillIsPricedAtItsDiscountWithoutAFrequency() {
        this.type.setInstrumentKind(InstrumentKind.TREASURY_BILL);
        this.type.setDefaultFrequency(4);
        limit(LimitCheck.Outcome.OK, "50.00");
        actAs(CAPTURER);

        final BigDecimal consideration = (BigDecimal) this.service.capture(captureCommand()).getChanges().get("consideration");

        // 500,000,000 / (1 + 12% x 90 / 365)
        assertEquals(new BigDecimal("485630655"), consideration);
        final ArgumentCaptor<TreasuryDeal> saved = ArgumentCaptor.forClass(TreasuryDeal.class);
        verify(this.dealRepository).saveAndFlush(saved.capture());
        assertEquals(0, saved.getValue().getFrequency());
        assertEquals(new BigDecimal("500000000"), saved.getValue().getExposureAmount(), "a bill counts at its face value");
    }

    @Test
    void aBondIsCapturedWithItsPremiumAndIsin() {
        this.type.setInstrumentKind(InstrumentKind.GOVERNMENT_BOND);
        limit(LimitCheck.Outcome.OK, "50.00");
        actAs(CAPTURER);

        this.service.capture(JsonCommand.from("""
                {"dealTypeId": 5, "counterpartyId": 7, "settlementAccountId": 3, "tradeDate": "2026-10-16", "valueDate": "2026-10-16",
                 "maturityDate": "2028-10-16", "issueDate": "2026-04-16", "amount": 100000000, "rate": 14, "cleanPrice": 102,
                 "frequency": 2, "isin": "ug0000001234"}"""));

        final ArgumentCaptor<TreasuryDeal> saved = ArgumentCaptor.forClass(TreasuryDeal.class);
        verify(this.dealRepository).saveAndFlush(saved.capture());
        assertEquals("UG0000001234", saved.getValue().getIsin());
        assertEquals(LocalDate.of(2026, 4, 16), saved.getValue().getIssueDate());
        assertEquals(new BigDecimal("2000000"), saved.getValue().getPremium());
        assertEquals(new BigDecimal("102000000"), saved.getValue().getConsideration());
    }

    @Test
    void aBorrowingUsesNoLimit() {
        this.type.setInstrumentKind(InstrumentKind.BORROWING);
        actAs(CAPTURER);

        final Map<String, Object> changes = this.service.capture(captureCommand()).getChanges();

        assertFalse(changes.containsKey("limitUtilisation"));
        verify(this.counterpartyService, never()).check(any(), any());
        verifyNoInteractions(this.limitEngine);
        assertNull(this.service.preview(captureCommand().json()).limit());
    }

    @Test
    void aDealNeedsAnActiveTypeAndAnOpenAccountAndATradeDateInThePast() {
        assertCode("deal.trade.date.in.future", () -> this.service.capture(
                JsonCommand.from(captureCommand().json().replace("\"tradeDate\": \"2026-10-16\"", "\"tradeDate\": \"2026-10-17\""))));

        this.account.setStatus(TreasuryAccountStatus.CLOSED);
        assertCode("deal.settlement.account.closed", () -> this.service.capture(captureCommand()));

        when(this.accountRepository.findById(3L)).thenReturn(Optional.empty());
        assertThrows(TreasuryAccountNotFoundException.class, () -> this.service.capture(captureCommand()));

        this.type.setActive(false);
        assertCode("deal.deal.type.inactive", () -> this.service.capture(captureCommand()));
        verify(this.dealRepository, never()).saveAndFlush(any());
    }

    @Test
    void aRefusalStandsWhenItCannotBeLoggedAsABreach() {
        limit(LimitCheck.Outcome.EXCEEDED, "120.00");
        doThrow(new IllegalStateException("log down")).when(this.limitEngine).dealRefused(any(), any(), any(), any());
        actAs(CAPTURER);

        assertCode("deal.limit.exceeded", () -> this.service.capture(captureCommand()));
        verify(this.limitEngine).dealRefused(any(), any(), any(), eq(CAPTURER));
    }

    @Test
    void theLimitEventNamesTheCurrencyTheLimitIsKeptIn() {
        this.counterparty.setLimitCurrencyCode("USD");
        limit(LimitCheck.Outcome.WARNING, "85.00");
        actAs(CAPTURER);

        this.service.capture(captureCommand());
        assertTrue(verifyEvent(TreasuryDealEventType.LIMIT_WARNING).getNote().endsWith("1200000000 USD"));

        this.counterparty.setExposureLimit(null);
        assertEquals("UGX", this.service.preview(captureCommand().json()).limit().exposureCurrencyCode(),
                "without a limit, the deal's own");
    }

    @Test
    void approvalAndConfirmationRecordWhoAndWhen() {
        final TreasuryDeal deal = deal(DealStatus.CAPTURED);
        limit(LimitCheck.Outcome.OK, "50.00");
        actAs(APPROVER);
        this.service.approve(40L, JsonCommand.from("{\"note\": \"Within mandate\"}"));
        assertEquals(APPROVER, deal.getApprovedBy());
        assertEquals(BUSINESS_DATE, deal.getApprovedOnDate());
        assertEquals("Within mandate", verifyEvent(TreasuryDealEventType.APPROVED).getNote());

        actAs(CONFIRMER);
        assertEquals("CONFIRMED",
                this.service.confirm(40L, JsonCommand.from("{\"confirmationReference\": \"SWIFT-300\"}")).getChanges().get("status"));
        assertEquals(CONFIRMER, deal.getConfirmedBy());
        assertEquals("SWIFT-300", deal.getConfirmationReference());
        assertEquals("SWIFT-300", verifyEvent(TreasuryDealEventType.CONFIRMED).getNote());
    }

    @Test
    void aDealNotYetSettledIsCancelledWithAReason() {
        final TreasuryDeal deal = deal(DealStatus.CONFIRMED);
        actAs(APPROVER);

        assertCode("deal.reason.required", () -> this.service.cancel(40L, JsonCommand.from("{}")));
        assertEquals("CANCELLED",
                this.service.cancel(40L, JsonCommand.from("{\"reason\": \"Counterparty withdrew\"}")).getChanges().get("status"));
        assertEquals("Counterparty withdrew", deal.getCloseReason());
        assertEquals(APPROVER, deal.getClosedBy());
        verifyEvent(TreasuryDealEventType.CANCELLED);
    }

    @Test
    void settlementMayOverdrawTheAccountWhenTheSettingsAllowIt() {
        final TreasuryDeal deal = deal(DealStatus.CONFIRMED);
        this.setting.setAllowInsufficientBalance(true);
        actAs(SETTLER);

        this.service.settle(40L, JsonCommand.from("{}"));

        assertEquals(DealStatus.SETTLED, deal.getStatus());
        verifyNoInteractions(this.balanceReader);
    }

    @Test
    void feesAreDeferredOnlyWhenTheTypeAmortisesThem() {
        this.setting.setAllowInsufficientBalance(true);
        actAs(SETTLER);
        final TreasuryDeal expensed = deal(DealStatus.CONFIRMED);
        expensed.setFees(new BigDecimal("1000"));
        this.service.settle(40L, JsonCommand.from("{}"));
        assertEquals(BigDecimal.ZERO, expensed.getFeeDeferred());
        assertTrue(postedLegs().contains(new Leg(1L, 24L, JournalEntryType.DEBIT, new BigDecimal("1000"))));

        this.type.setFeeMethod(FeeMethod.AMORTISE);
        final TreasuryDeal deferred = deal(DealStatus.CONFIRMED);
        deferred.setFees(new BigDecimal("1000"));
        deferred.setExternalReference("MM-77");
        assertCode("deal.deal.type.gl.account.missing", () -> this.service.settle(40L, JsonCommand.from("{}")));
        this.type.setDeferredFeeGlAccountId(28L);
        clearInvocations(this.journalPoster);
        this.service.settle(40L, JsonCommand.from("{}"));
        assertEquals(new BigDecimal("1000"), deferred.getFeeDeferred());
        assertTrue(postedLegs().contains(new Leg(1L, 28L, JournalEntryType.DEBIT, new BigDecimal("1000"))));
    }

    @Test
    void aBondSettlesOnlyWithTheAccountsItNeeds() {
        this.type.setInstrumentKind(InstrumentKind.GOVERNMENT_BOND);
        this.setting.setAllowInsufficientBalance(true);
        actAs(SETTLER);
        // half way through a coupon period: accrued interest is bought with the bond
        final TreasuryDeal bond = deal(DealStatus.CONFIRMED);
        bond.setMaturityDate(LocalDate.of(2028, 1, 16));
        bond.setFrequency(2);
        bond.setCleanPrice(new BigDecimal("102"));
        assertCode("deal.deal.type.gl.account.missing", () -> this.service.settle(40L, JsonCommand.from("{}")));
        this.type.setPremiumGlAccountId(26L);
        assertCode("deal.deal.type.gl.account.missing", () -> this.service.settle(40L, JsonCommand.from("{}")));
        this.type.setInterestReceivableGlAccountId(21L);
        bond.setCleanPrice(new BigDecimal("98"));
        assertCode("deal.deal.type.gl.account.missing", () -> this.service.settle(40L, JsonCommand.from("{}")));
        this.type.setDiscountGlAccountId(27L);

        this.service.settle(40L, JsonCommand.from("{}"));

        assertTrue(postedLegs().contains(new Leg(1L, 27L, JournalEntryType.CREDIT, new BigDecimal("10000000"))));
    }

    @Test
    void aRolledDealIsCapturedAndCanCarryTheOriginalApproval() {
        final TreasuryDeal draft = deal(DealStatus.SETTLED);
        draft.setId(null);
        draft.setRolledFromDealId(39L);
        limit(LimitCheck.Outcome.OK, "50.00");

        final TreasuryDeal rolled = this.service.captureRolledDeal(draft, SETTLER, new HashMap<>());

        assertEquals(DealStatus.CAPTURED, rolled.getStatus());
        assertEquals(SETTLER, rolled.getCapturedBy());
        assertEquals("Rolled over from deal 39", verifyEvent(TreasuryDealEventType.CAPTURED).getNote());

        this.service.approveRolledDeal(rolled, APPROVER, "Pre-approved");
        assertEquals(DealStatus.APPROVED, rolled.getStatus());
        assertEquals(APPROVER, rolled.getApprovedBy());
        assertEquals("Pre-approved", verifyEvent(TreasuryDealEventType.APPROVED).getNote());
    }

    @Test
    void rejectingARolledDealLetsTheOldDealBeRolledOverAgain() {
        deal(DealStatus.CAPTURED).setRolledFromDealId(39L);
        final TreasuryDeal old = rolledInto(40L, DealStatus.SETTLED);
        actAs(APPROVER);

        this.service.reject(40L, JsonCommand.from("{\"reason\": \"Rate off market\"}"));

        assertNull(old.getRolledToDealId());
        assertNull(old.getRolledOverBy());
        assertEquals(DealStatus.SETTLED, old.getStatus());
        verify(this.dealRepository).saveAndFlush(old);
        assertEquals("Not rolled over: deal 40 was REJECTED", verifyEvent(TreasuryDealEventType.UPDATED).getNote());
    }

    @Test
    void cancellingARolledDealAfterTheOldOneEndedLeavesTheOldOneMatured() {
        deal(DealStatus.APPROVED).setRolledFromDealId(39L);
        final TreasuryDeal old = rolledInto(40L, DealStatus.ROLLED_OVER);
        actAs(APPROVER);

        this.service.cancel(40L, JsonCommand.from("{\"reason\": \"Counterparty withdrew\"}"));

        assertNull(old.getRolledToDealId());
        assertEquals(DealStatus.MATURED, old.getStatus());
    }

    @Test
    void closingARolledDealLeavesAnOldDealRolledElsewhereAlone() {
        deal(DealStatus.CAPTURED).setRolledFromDealId(39L);
        final TreasuryDeal old = rolledInto(41L, DealStatus.SETTLED);
        actAs(APPROVER);

        this.service.reject(40L, JsonCommand.from("{\"reason\": \"x\"}"));

        assertEquals(41L, old.getRolledToDealId());
    }

    private TreasuryDeal rolledInto(final Long newDealId, final DealStatus status) {
        final TreasuryDeal old = new TreasuryDeal();
        old.setId(39L);
        old.setStatus(status);
        old.setRolledToDealId(newDealId);
        old.setRolledOverBy(SETTLER);
        when(this.dealRepository.findById(39L)).thenReturn(Optional.of(old));
        return old;
    }

    private TreasuryDealEvent verifyEvent(final TreasuryDealEventType type) {
        final ArgumentCaptor<TreasuryDealEvent> events = ArgumentCaptor.forClass(TreasuryDealEvent.class);
        verify(this.eventRepository, atLeastOnce()).save(events.capture());
        return events.getAllValues().stream().filter(e -> e.getEventType() == type).findFirst().orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private List<Leg> postedLegs() {
        final ArgumentCaptor<List<Leg>> legs = ArgumentCaptor.forClass(List.class);
        verify(this.journalPoster).post(any(), any(), any(), any(), any(), any(), legs.capture());
        return legs.getValue();
    }

    private static JsonCommand capture(final String extra) {
        return JsonCommand.from(captureCommand().json().replace("\"rate\": 12", "\"rate\": 12" + extra));
    }

    private TreasuryDeal deal(final DealStatus status) {
        final TreasuryDeal deal = new TreasuryDeal();
        deal.setId(40L);
        deal.setDealTypeId(5L);
        deal.setCounterpartyId(7L);
        deal.setSettlementAccountId(3L);
        deal.setOfficeId(1L);
        deal.setCurrencyCode("UGX");
        deal.setTradeDate(BUSINESS_DATE);
        deal.setValueDate(BUSINESS_DATE);
        deal.setMaturityDate(BUSINESS_DATE.plusDays(90));
        deal.setAmount(new BigDecimal("500000000"));
        deal.setRate(new BigDecimal("12"));
        deal.setDayCount(DayCount.ACT_365);
        deal.setFees(BigDecimal.ZERO);
        deal.setClassification(DealClassification.AMORTISED_COST);
        deal.setConsideration(new BigDecimal("500000000"));
        deal.setExposureAmount(new BigDecimal("500000000"));
        deal.setStatus(status);
        deal.setCapturedBy(CAPTURER);
        when(this.dealRepository.findById(40L)).thenReturn(Optional.of(deal));
        return deal;
    }

    private void limit(final LimitCheck.Outcome outcome, final String utilisation) {
        when(this.counterpartyService.check(eq(this.counterparty), any()))
                .thenReturn(new LimitCheck.Result(outcome, new BigDecimal("1200000000"), new BigDecimal(utilisation), BigDecimal.ZERO,
                        new BigDecimal("1200000000")));
    }

    private void actAs(final long userId) {
        when(this.actor.userId(any())).thenReturn(userId);
    }

    private static JsonCommand captureCommand() {
        return JsonCommand.from("{\"dealTypeId\": 5, \"counterpartyId\": 7, \"settlementAccountId\": 3, \"tradeDate\": \"2026-10-16\","
                + " \"valueDate\": \"2026-10-16\", \"maturityDate\": \"2027-01-14\", \"amount\": 500000000, \"rate\": 12}");
    }

    private static void assertCode(final String suffix, final org.junit.jupiter.api.function.Executable call) {
        assertEquals("error.msg.treasury." + suffix, assertThrows(TreasuryWorkflowException.class, call).getGlobalisationMessageCode());
    }
}
