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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.treasury.deal.DealStatus;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountStatus;
import org.apache.fineract.treasury.domain.TreasuryAccountType;
import org.apache.fineract.treasury.domain.TreasuryAgentFloatRepository;
import org.apache.fineract.treasury.domain.TreasuryAgentFloatStatus;
import org.apache.fineract.treasury.domain.TreasuryDealRepository;
import org.apache.fineract.treasury.domain.TreasuryTransferRepository;
import org.apache.fineract.treasury.exception.TreasuryAccountException;
import org.apache.fineract.treasury.exception.TreasuryAccountNotFoundException;
import org.apache.fineract.treasury.serialization.TreasuryAccountDataValidator;
import org.apache.fineract.treasury.service.TreasuryReferenceDataLookup.GlAccountInfo;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Treasury accounts created, changed and closed. */
class TreasuryAccountWriteTest {

    private static final String NEW_ACCOUNT = """
            {"code": "stanbic-ugx", "name": " Stanbic ", "accountType": "bank", "glAccountId": 12, "officeId": 1, "currencyCode": "ugx",
             "counterpartyName": "Stanbic Bank", "externalAccountNumber": "9030", "minBalance": 100, "maxBalance": 500}""";

    private final FromJsonHelper json = new FromJsonHelper();
    private final TreasuryAccountRepository repository = mock(TreasuryAccountRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasuryTransferRepository transfers = mock(TreasuryTransferRepository.class);
    private final TreasuryAgentFloatRepository floats = mock(TreasuryAgentFloatRepository.class);
    private final TreasuryDealRepository deals = mock(TreasuryDealRepository.class);
    private final TreasuryAccountWritePlatformServiceImpl service = new TreasuryAccountWritePlatformServiceImpl(
            new TreasuryAccountDataValidator(this.json), this.repository, this.lookup, this.transfers, this.floats, this.deals);
    private List<TreasuryAccount> stored;

    @BeforeEach
    void setUp() {
        this.stored = StoredEntities.keep(this.repository);
        when(this.lookup.findGlAccount(anyLong())).thenAnswer(call -> Optional.of(new GlAccountInfo(call.getArgument(0),
                TreasuryReferenceDataLookup.GL_CLASSIFICATION_ASSET, TreasuryReferenceDataLookup.GL_USAGE_DETAIL, false)));
        when(this.lookup.officeExists(anyLong())).thenReturn(true);
        when(this.lookup.isOrganisationCurrency(anyString())).thenReturn(true);
        when(this.repository.findByGlAccountIdAndOfficeIdAndCurrencyCodeAndStatus(anyLong(), anyLong(), anyString(), any()))
                .thenReturn(List.of());
    }

    @Test
    void anAccountIsCreatedActiveWithItsCodesInUpperCase() {
        final CommandProcessingResult result = this.service.createAccount(command(NEW_ACCOUNT));

        final TreasuryAccount account = this.stored.getFirst();
        assertThat(result.getResourceId()).isEqualTo(account.getId());
        assertThat(result.getOfficeId()).isEqualTo(1L);
        assertThat(account.getCode()).isEqualTo("STANBIC-UGX");
        assertThat(account.getName()).isEqualTo("Stanbic");
        assertThat(account.getAccountType()).isEqualTo(TreasuryAccountType.BANK);
        assertThat(account.getGlAccountId()).isEqualTo(12L);
        assertThat(account.getCurrencyCode()).isEqualTo("UGX");
        assertThat(account.getCounterpartyName()).isEqualTo("Stanbic Bank");
        assertThat(account.getExternalAccountNumber()).isEqualTo("9030");
        assertThat(account.getMinBalance()).isEqualByComparingTo("100");
        assertThat(account.getMaxBalance()).isEqualByComparingTo("500");
        assertThat(account.getStatus()).isEqualTo(TreasuryAccountStatus.ACTIVE);
    }

    @Test
    void aCodeIsUsedOnce() {
        when(this.repository.existsByCode("STANBIC-UGX")).thenReturn(true);

        assertRefused("duplicate.code", () -> this.service.createAccount(command(NEW_ACCOUNT)));
        assertThat(this.stored).isEmpty();
    }

    @Test
    void aNewAccountHasItsReferencesChecked() {
        when(this.lookup.officeExists(1L)).thenReturn(false);

        assertRefused("office.not.found", () -> this.service.createAccount(command(NEW_ACCOUNT)));
        assertThat(this.stored).isEmpty();
    }

    @Test
    void onlyTheFieldsSentAreChanged() {
        final TreasuryAccount account = account();

        final CommandProcessingResult result = this.service.updateAccount(1L, command("""
                {"name": "Stanbic main", "accountType": "central_bank", "counterpartyName": "BoU", "externalAccountNumber": null,
                 "minBalance": 100.00, "maxBalance": null}"""));

        assertThat(result.getChanges()).containsOnlyKeys("name", "accountType", "counterpartyName", "externalAccountNumber", "maxBalance");
        assertThat(account.getName()).isEqualTo("Stanbic main");
        assertThat(account.getAccountType()).isEqualTo(TreasuryAccountType.CENTRAL_BANK);
        assertThat(account.getCounterpartyName()).isEqualTo("BoU");
        assertThat(account.getExternalAccountNumber()).isNull();
        assertThat(account.getMinBalance()).isEqualByComparingTo("100");
        assertThat(account.getMaxBalance()).isNull();
        assertThat(account.getCurrencyCode()).isEqualTo("UGX");
    }

    @Test
    void theSameValuesChangeNothing() {
        account();

        final CommandProcessingResult result = this.service.updateAccount(1L,
                command(NEW_ACCOUNT.replace("\"code\": \"stanbic-ugx\", ", "")));

        assertThat(result.getChanges()).isNullOrEmpty();
        verify(this.repository, never()).saveAndFlush(any());
    }

    @Test
    void theMinimumIsComparedWithTheStoredMaximum() {
        account();

        assertThatThrownBy(() -> this.service.updateAccount(1L, command("{\"minBalance\": 501}")))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void bothBalancesCanBeRaisedTogether() {
        account();

        assertThat(this.service.updateAccount(1L, command("{\"minBalance\": 501, \"maxBalance\": 501}")).getChanges())
                .containsOnlyKeys("minBalance", "maxBalance");
    }

    @Test
    void aMoveIsCheckedLikeANewAccount() {
        final TreasuryAccount account = account();

        assertThat(
                this.service.updateAccount(1L, command("{\"glAccountId\": 13, \"officeId\": 2, \"currencyCode\": \"usd\"}")).getChanges())
                .containsOnlyKeys("glAccountId", "officeId", "currencyCode");
        assertThat(account.getGlAccountId()).isEqualTo(13L);
        assertThat(account.getOfficeId()).isEqualTo(2L);
        assertThat(account.getCurrencyCode()).isEqualTo("USD");

        when(this.lookup.isOrganisationCurrency("KES")).thenReturn(false);
        assertRefused("currency.not.organisation.currency", () -> this.service.updateAccount(1L, command("{\"currencyCode\": \"KES\"}")));
    }

    @ParameterizedTest
    @ValueSource(strings = { "{\"glAccountId\": 13}", "{\"officeId\": 2}", "{\"currencyCode\": \"USD\"}" })
    void anAccountInUseIsNotMoved(final String move) {
        final TreasuryAccount account = account();
        openTransfers(1);
        assertRefused("open.transfers", () -> this.service.updateAccount(1L, command(move)));
        asStored(account);
        openTransfers(0);
        activeFloats(1);
        assertRefused("active.agent.floats", () -> this.service.updateAccount(1L, command(move)));
        asStored(account);
        activeFloats(0);
        openDeals(1);
        assertRefused("open.deals", () -> this.service.updateAccount(1L, command(move)));
        verify(this.repository, never()).saveAndFlush(any());
    }

    @Test
    void anAccountInUseCanBeRenamed() {
        account();
        openTransfers(1);
        activeFloats(1);
        openDeals(1);

        assertThat(this.service.updateAccount(1L, command("{\"name\": \"Other\"}")).getChanges()).containsOnlyKeys("name");
    }

    @Test
    void anAccountInUseIsNotClosed() {
        final TreasuryAccount account = account();
        openTransfers(2);
        assertRefused("open.transfers", () -> this.service.closeAccount(1L, command("{}")));
        openTransfers(0);
        activeFloats(2);
        assertRefused("active.agent.floats", () -> this.service.closeAccount(1L, command("{}")));
        activeFloats(0);
        openDeals(2);
        assertRefused("open.deals", () -> this.service.closeAccount(1L, command("{}")));
        assertThat(account.isActive()).isTrue();
    }

    @Test
    void aClosedAccountStaysAsItIs() {
        final TreasuryAccount account = account();

        assertThat(this.service.closeAccount(1L, command("{}")).getChanges()).containsEntry("status", "CLOSED");
        assertThat(account.getStatus()).isEqualTo(TreasuryAccountStatus.CLOSED);
        assertRefused("closed", () -> this.service.closeAccount(1L, command("{}")));
        assertRefused("closed", () -> this.service.updateAccount(1L, command("{\"name\": \"Other\"}")));
    }

    @Test
    void anUnknownAccountIsNotFound() {
        assertThatThrownBy(() -> this.service.updateAccount(9L, command("{\"name\": \"Other\"}")))
                .isInstanceOf(TreasuryAccountNotFoundException.class);
        assertThatThrownBy(() -> this.service.closeAccount(9L, command("{}"))).isInstanceOf(TreasuryAccountNotFoundException.class);
    }

    private TreasuryAccount account() {
        this.service.createAccount(command(NEW_ACCOUNT));
        org.mockito.Mockito.clearInvocations(this.repository);
        return this.stored.getFirst();
    }

    /** What a refused change leaves in the database. */
    private static void asStored(final TreasuryAccount account) {
        account.setGlAccountId(12L);
        account.setOfficeId(1L);
        account.setCurrencyCode("UGX");
    }

    private void openTransfers(final long count) {
        when(this.transfers.countByAccountAndStatusIn(eq(1L), any())).thenReturn(count);
    }

    private void activeFloats(final long count) {
        when(this.floats.countByTreasuryAccountIdAndStatus(1L, TreasuryAgentFloatStatus.ACTIVE)).thenReturn(count);
    }

    /** Only when asked for exactly the deals still to pay or be paid. */
    private void openDeals(final long count) {
        final List<DealStatus> open = List.of(DealStatus.CAPTURED, DealStatus.APPROVED, DealStatus.CONFIRMED, DealStatus.SETTLED);
        when(this.deals.countBySettlementAccountIdAndStatusIn(eq(1L),
                argThat(asked -> asked != null && asked.size() == open.size() && asked.containsAll(open)))).thenReturn(count);
    }

    private static JsonCommand command(final String body) {
        return JsonCommand.from(body);
    }

    private static void assertRefused(final String code, final ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(TreasuryAccountException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.treasury.account." + code));
    }
}
