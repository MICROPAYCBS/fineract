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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.PersistenceException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccount;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.organisation.staff.domain.StaffRepository;
import org.apache.fineract.organisation.staff.exception.StaffNotFoundException;
import org.apache.fineract.organisation.teller.data.CashierTransactionDataValidator;
import org.apache.fineract.organisation.teller.domain.CashLegalTenderLine;
import org.apache.fineract.organisation.teller.domain.CashLegalTenderSourceType;
import org.apache.fineract.organisation.teller.domain.Cashier;
import org.apache.fineract.organisation.teller.domain.CashierRepository;
import org.apache.fineract.organisation.teller.domain.CashierTransaction;
import org.apache.fineract.organisation.teller.domain.CashierTransactionRepository;
import org.apache.fineract.organisation.teller.domain.Teller;
import org.apache.fineract.organisation.teller.domain.TellerRepositoryWrapper;
import org.apache.fineract.organisation.teller.exception.CashierExistForTellerException;
import org.apache.fineract.organisation.teller.exception.CashierNotFoundException;
import org.apache.fineract.organisation.teller.serialization.TellerCommandFromApiJsonDeserializer;
import org.apache.fineract.organisation.teller.service.LegalTenderBreakdownValidator;
import org.apache.fineract.organisation.teller.service.LegalTenderBreakdownWritePlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class TellerWritePlatformServiceJpaImplTest {

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private TellerCommandFromApiJsonDeserializer fromApiJsonDeserializer;
    @Mock
    private TellerRepositoryWrapper tellerRepositoryWrapper;
    @Mock
    private OfficeRepositoryWrapper officeRepositoryWrapper;
    @Mock
    private StaffRepository staffRepository;
    @Mock
    private CashierRepository cashierRepository;
    @Mock
    private CashierTransactionRepository cashierTxnRepository;
    @Mock
    private JournalEntryRepository glJournalEntryRepository;
    @Mock
    private FinancialActivityAccountRepositoryWrapper financialActivityAccountRepositoryWrapper;
    @Mock
    private CashierTransactionDataValidator cashierTransactionDataValidator;
    @Mock
    private LegalTenderBreakdownValidator legalTenderBreakdownValidator;
    @Mock
    private LegalTenderBreakdownWritePlatformService legalTenderBreakdownWritePlatformService;
    @Mock
    private TillPostingDates postingDates;

    private MicropayTellerWritePlatformServiceJpaImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 10, 9))));
        this.service = new MicropayTellerWritePlatformServiceJpaImpl(this.context, this.fromApiJsonDeserializer,
                this.tellerRepositoryWrapper, this.officeRepositoryWrapper, this.staffRepository, this.cashierRepository,
                this.cashierTxnRepository, this.glJournalEntryRepository, this.financialActivityAccountRepositoryWrapper,
                this.cashierTransactionDataValidator, this.legalTenderBreakdownValidator, this.legalTenderBreakdownWritePlatformService,
                this.postingDates);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    /**
     * A cashier transaction of 500 USD by the given user on a till in the given office. The ids are lenient because
     * only some paths read them.
     */
    private JsonCommand cashierTransaction(final long userId, final long officeId) {
        final AppUser user = mock(AppUser.class);
        lenient().when(user.getId()).thenReturn(userId);
        when(this.context.authenticatedUser()).thenReturn(user);

        final Office office = mock(Office.class);
        lenient().when(office.getId()).thenReturn(officeId);
        final Teller teller = mock(Teller.class);
        when(teller.getOffice()).thenReturn(office);
        when(teller.getId()).thenReturn(2L);
        final Cashier cashier = mock(Cashier.class);
        when(cashier.getId()).thenReturn(9L);
        when(cashier.getTeller()).thenReturn(teller);
        when(this.cashierRepository.findById(1L)).thenReturn(Optional.of(cashier));

        final JsonCommand command = mock(JsonCommand.class);
        when(command.json()).thenReturn("{}");
        when(command.entityId()).thenReturn(2L);
        when(command.stringValueOfParameterNamed(anyString())).thenReturn(null);
        when(command.stringValueOfParameterNamed("currencyCode")).thenReturn("USD");
        final BigDecimal txnAmount = new BigDecimal("500");
        when(command.bigDecimalValueOfParameterNamed("txnAmount")).thenReturn(txnAmount);

        final CashLegalTenderLine line = new CashLegalTenderLine();
        when(this.legalTenderBreakdownValidator.validateAndBuildLinesRequired(command, "USD", txnAmount,
                CashLegalTenderSourceType.CASHIER_TXN, null)).thenReturn(List.of(line));
        when(this.cashierTxnRepository.saveAndFlush(any(CashierTransaction.class))).thenAnswer(invocation -> {
            final CashierTransaction saved = invocation.getArgument(0);
            saved.setId(77L);
            return saved;
        });

        final FinancialActivityAccount activityAccount = mock(FinancialActivityAccount.class);
        when(activityAccount.getGlAccount()).thenReturn(mock(GLAccount.class));
        when(this.financialActivityAccountRepositoryWrapper.findByFinancialActivityTypeWithNotFoundDetection(anyInt()))
                .thenReturn(activityAccount);
        return command;
    }

    /** Checks both sides of the entry share one transaction id that fits the column, and returns it. */
    private String journalTransactionId() {
        final ArgumentCaptor<JournalEntry> entries = ArgumentCaptor.forClass(JournalEntry.class);
        verify(this.glJournalEntryRepository, times(2)).saveAndFlush(entries.capture());
        final String id = entries.getAllValues().get(0).getTransactionId();
        assertEquals(id, entries.getAllValues().get(1).getTransactionId(), "both sides of the entry share one transaction id");
        assertTrue(id.length() <= 50, id);
        return id;
    }

    @Test
    void allocateFlushesCashierTransactionBeforeLinkingLegalTenderLines() {
        final JsonCommand command = cashierTransaction(1L, 1L);

        final CommandProcessingResult result = this.service.allocateCashToCashier(1L, command);

        @SuppressWarnings("unchecked")
        final ArgumentCaptor<List<CashLegalTenderLine>> lines = ArgumentCaptor.forClass(List.class);
        verify(this.legalTenderBreakdownWritePlatformService).saveLines(lines.capture());
        assertEquals(77L, lines.getValue().get(0).getSourceId());
        assertEquals(77L, result.getSubResourceId());
        verify(this.cashierTxnRepository, never()).save(any());
    }

    @Test
    void allocateWorksForLargeUserAndOfficeIds() {
        // The id used to be the time, user id and office id joined and read as a long: 20 digits here, which overflowed
        this.service.allocateCashToCashier(1L, cashierTransaction(1000L, 100L));

        assertTrue(journalTransactionId().startsWith("CT-"));
    }

    @Test
    void settleWorksForLargeUserAndOfficeIds() {
        this.service.settleCashFromCashier(1L, cashierTransaction(1000L, 100L));

        assertTrue(journalTransactionId().startsWith("CT-"));
    }

    // ---- branches

    private Teller tellerOf(final String hierarchy) {
        final Office office = mock(Office.class);
        lenient().when(office.getHierarchy()).thenReturn(hierarchy);
        lenient().when(office.getId()).thenReturn(3L);
        final Teller teller = mock(Teller.class);
        lenient().when(teller.getOffice()).thenReturn(office);
        lenient().when(teller.officeId()).thenReturn(3L);
        lenient().when(teller.getId()).thenReturn(2L);
        lenient().when(this.tellerRepositoryWrapper.findOneWithNotFoundDetection(2L)).thenReturn(teller);
        lenient().when(this.officeRepositoryWrapper.findOneWithNotFoundDetection(3L)).thenReturn(office);
        final Cashier cashier = mock(Cashier.class);
        lenient().when(cashier.getTeller()).thenReturn(teller);
        lenient().when(cashier.getId()).thenReturn(1L);
        lenient().when(this.cashierRepository.findById(1L)).thenReturn(Optional.of(cashier));
        return teller;
    }

    private JsonCommand request() {
        final JsonCommand command = mock(JsonCommand.class);
        lenient().when(command.entityId()).thenReturn(2L);
        lenient().when(command.json()).thenReturn("{}");
        lenient().when(command.longValueOfParameterNamed("officeId")).thenReturn(3L);
        lenient().when(command.longValueOfParameterNamed("staffId")).thenReturn(5L);
        lenient().when(this.staffRepository.findById(5L)).thenReturn(Optional.of(mock(Staff.class)));
        return command;
    }

    /** The user of a branch, who may act on the given office or not. */
    private void userWho(final boolean mayActOnOffice3) {
        final Office own = mock(Office.class);
        lenient().when(own.getId()).thenReturn(4L);
        lenient().when(own.doesNotHaveAnOfficeInHierarchyWithId(3L)).thenReturn(!mayActOnOffice3);
        final AppUser user = mock(AppUser.class);
        lenient().when(user.getOffice()).thenReturn(own);
        lenient().when(this.context.authenticatedUser()).thenReturn(user);
        lenient().when(this.officeRepositoryWrapper.findOfficeHierarchy(4L)).thenReturn(own);
        if (!mayActOnOffice3) {
            lenient().doThrow(new NoAuthorizationException("other branch")).when(this.context).validateAccessRights(".3.");
        }
    }

    @Test
    void nothingIsDoneForATellerOfAnotherBranch() {
        tellerOf(".3.");
        userWho(false);
        final JsonCommand command = request();
        assertThrows(NoAuthorizationException.class, () -> this.service.createTeller(command));
        assertThrows(NoAuthorizationException.class, () -> this.service.modifyTeller(2L, command));
        assertThrows(NoAuthorizationException.class, () -> this.service.deleteTeller(2L));
        assertThrows(NoAuthorizationException.class, () -> this.service.allocateCashierToTeller(2L, command));
        assertThrows(NoAuthorizationException.class, () -> this.service.updateCashierAllocation(2L, 1L, command));
        assertThrows(NoAuthorizationException.class, () -> this.service.deleteCashierAllocation(2L, 1L, command));
        assertThrows(NoAuthorizationException.class, () -> this.service.allocateCashToCashier(1L, command));
        assertThrows(NoAuthorizationException.class, () -> this.service.settleCashFromCashier(1L, command));
        verify(this.tellerRepositoryWrapper, never()).saveAndFlush(any());
        verify(this.tellerRepositoryWrapper, never()).delete(any());
        verify(this.cashierRepository, never()).save(any());
        verify(this.cashierRepository, never()).delete(any(Cashier.class));
        verify(this.cashierTxnRepository, never()).saveAndFlush(any());
    }

    @Test
    void aTellerCannotBeMovedToAnotherBranch() {
        final Teller teller = tellerOf(".4.");
        final Office target = mock(Office.class);
        when(target.getHierarchy()).thenReturn(".3.");
        when(this.officeRepositoryWrapper.findOneWithNotFoundDetection(3L)).thenReturn(target);
        userWho(true);
        doThrow(new NoAuthorizationException("other branch")).when(this.context).validateAccessRights(".3.");

        assertThrows(NoAuthorizationException.class, () -> this.service.modifyTeller(2L, request()));
        verify(teller, never()).update(any(), any());
    }

    @Test
    void aCashierIsOnlyReachedThroughItsOwnTeller() {
        tellerOf(".3.");
        userWho(true);
        final Teller mine = mock(Teller.class);
        lenient().when(mine.officeId()).thenReturn(3L);
        when(this.tellerRepositoryWrapper.findOneWithNotFoundDetection(8L)).thenReturn(mine);
        final JsonCommand command = request();
        when(command.entityId()).thenReturn(8L);
        assertThrows(CashierNotFoundException.class, () -> this.service.updateCashierAllocation(8L, 1L, command));
        assertThrows(CashierNotFoundException.class, () -> this.service.deleteCashierAllocation(8L, 1L, command));
        assertThrows(CashierNotFoundException.class, () -> this.service.allocateCashToCashier(1L, command));
        assertThrows(CashierNotFoundException.class, () -> this.service.settleCashFromCashier(1L, command));
        assertThrows(CashierNotFoundException.class, () -> this.service.deleteCashierAllocation(2L, 99L, command));
    }

    @Test
    void aCashierWithCashTransactionsIsNotDeleted() {
        tellerOf(".3.");
        userWho(true);
        when(this.cashierTxnRepository.count(ArgumentMatchers.<Specification<CashierTransaction>>any())).thenReturn(1L, 0L);
        assertEquals("error.msg.cashier.has.transactions",
                assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.deleteCashierAllocation(2L, 1L, request()))
                        .getGlobalisationMessageCode());
        verify(this.cashierRepository, never()).delete(any(Cashier.class));

        assertEquals(1L, this.service.deleteCashierAllocation(2L, 1L, request()).getResourceId());
        verify(this.cashierRepository).delete(any(Cashier.class));
    }

    @Test
    void cashIsNotMovedOnAClosedDate() {
        final JsonCommand command = cashierTransactionOnAClosedDate();
        assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.allocateCashToCashier(1L, command));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> this.service.settleCashFromCashier(1L, command));
        verify(this.cashierTxnRepository, never()).saveAndFlush(any());
        verify(this.glJournalEntryRepository, never()).saveAndFlush(any());
    }

    private JsonCommand cashierTransactionOnAClosedDate() {
        tellerOf(".3.");
        userWho(true);
        final JsonCommand command = request();
        final LocalDate date = LocalDate.of(2026, 9, 30);
        when(command.localDateValueOfParameterNamed("txnDate")).thenReturn(date);
        doThrow(new GeneralPlatformDomainRuleException("error.msg.till.accounting.closed", "closed")).when(this.postingDates)
                .requireOpen(any(), eq(date));
        return command;
    }

    // ---- tellers and cashiers

    @Test
    void aTellerIsCreatedChangedAndDeleted() {
        final Teller teller = tellerOf(".3.");
        userWho(true);
        final JsonCommand command = request();
        when(command.stringValueOfParameterNamed("name")).thenReturn("Till 1");
        when(command.integerValueOfParameterNamed("status")).thenReturn(300);
        assertEquals(3L, this.service.createTeller(command).getOfficeId());
        verify(this.tellerRepositoryWrapper).saveAndFlush(any());

        when(teller.update(any(), eq(command))).thenReturn(Map.of()).thenReturn(Map.of("name", "Till 2"));
        assertEquals(null, this.service.modifyTeller(2L, command).getChanges());
        verify(this.tellerRepositoryWrapper, never()).saveAndFlush(teller);
        assertEquals("Till 2", this.service.modifyTeller(2L, command).getChanges().get("name"));
        verify(this.tellerRepositoryWrapper).saveAndFlush(teller);

        final Cashier cashier = mock(Cashier.class);
        when(cashier.getTeller()).thenReturn(teller);
        when(teller.getCashiers()).thenReturn(Set.of(cashier)).thenReturn(Set.of());
        assertThrows(CashierExistForTellerException.class, () -> this.service.deleteTeller(2L));
        verify(this.tellerRepositoryWrapper, never()).delete(any());
        assertEquals(2L, this.service.deleteTeller(2L).getResourceId());
        verify(this.tellerRepositoryWrapper).delete(teller);
    }

    @Test
    void aTellerNameIsUsedOncePerBranch() {
        tellerOf(".3.");
        userWho(true);
        final JsonCommand command = request();
        when(command.stringValueOfParameterNamed("name")).thenReturn("Till 1");
        when(command.integerValueOfParameterNamed("status")).thenReturn(300);
        doThrow(new DataIntegrityViolationException("x", new IllegalStateException("violates m_tellers_office_name_unq")))
                .doThrow(new DataIntegrityViolationException("x", new IllegalStateException("something else")))
                .doThrow(new PersistenceException(new IllegalStateException("x", new IllegalStateException("m_tellers_office_name_unq"))))
                .when(this.tellerRepositoryWrapper).saveAndFlush(any());
        final PlatformDataIntegrityException duplicate = assertThrows(PlatformDataIntegrityException.class,
                () -> this.service.createTeller(command));
        assertEquals("error.msg.teller.duplicate.name", duplicate.getGlobalisationMessageCode());
        final RuntimeException other = assertThrows(RuntimeException.class, () -> this.service.createTeller(command));
        assertTrue(other.getMessage().contains("something else"), other.getMessage());
        assertThrows(PlatformDataIntegrityException.class, () -> this.service.createTeller(command));
    }

    @Test
    void aCashierWorksFullDaysOrSetHours() {
        tellerOf(".3.");
        userWho(true);
        final JsonCommand command = request();
        when(command.booleanObjectValueOfParameterNamed("isFullDay")).thenReturn(true, false, false);
        when(command.longValueOfParameterNamed("hourStartTime")).thenReturn(8L);
        when(command.longValueOfParameterNamed("minStartTime")).thenReturn(0L, 15L);
        when(command.longValueOfParameterNamed("hourEndTime")).thenReturn(17L);
        when(command.longValueOfParameterNamed("minEndTime")).thenReturn(0L, 45L);
        for (int i = 0; i < 3; i++) {
            assertEquals(2L, this.service.allocateCashierToTeller(2L, command).getResourceId());
        }
        final ArgumentCaptor<Cashier> saved = ArgumentCaptor.forClass(Cashier.class);
        verify(this.cashierRepository, times(3)).save(saved.capture());
        assertEquals("8:00", saved.getAllValues().get(1).getStartTime());
        assertEquals("17:00", saved.getAllValues().get(1).getEndTime());
        assertEquals("8:15", saved.getAllValues().get(2).getStartTime());
        assertEquals("17:45", saved.getAllValues().get(2).getEndTime());
        verify(this.cashierTransactionDataValidator, times(3)).validateCashierAllowedDateAndTime(any(), any());

        when(this.staffRepository.findById(5L)).thenReturn(Optional.empty());
        assertThrows(StaffNotFoundException.class, () -> this.service.allocateCashierToTeller(2L, command));
    }

    @Test
    void anOverlapIsOnlyLookedForWhenTheStaffOrTheTimesChange() {
        tellerOf(".3.");
        userWho(true);
        final Cashier cashier = this.cashierRepository.findById(1L).orElseThrow();
        final JsonCommand command = request();
        final Staff staff = this.staffRepository.findById(5L).orElseThrow();
        when(staff.getId()).thenReturn(5L);
        when(cashier.getStaff()).thenReturn(staff);
        when(cashier.update(command)).thenReturn(Map.of()).thenReturn(Map.of("description", "x")).thenReturn(Map.of("endDate", "x"));

        this.service.updateCashierAllocation(2L, 1L, command);
        verify(this.cashierRepository, never()).saveAndFlush(any());
        this.service.updateCashierAllocation(2L, 1L, command);
        verify(this.cashierTransactionDataValidator, never()).validateCashierAllowedDateAndTime(any(), any());
        assertEquals(1L, this.service.updateCashierAllocation(2L, 1L, command).getSubResourceId());
        verify(this.cashierTransactionDataValidator).validateCashierAllowedDateAndTime(any(), any());
        verify(this.cashierRepository, times(2)).saveAndFlush(cashier);

        final Staff before = mock(Staff.class);
        when(before.getId()).thenReturn(6L);
        when(cashier.getStaff()).thenReturn(before);
        when(cashier.update(command)).thenReturn(Map.of("staffId", 5L));
        this.service.updateCashierAllocation(2L, 1L, command);
        verify(this.cashierTransactionDataValidator, times(2)).validateCashierAllowedDateAndTime(any(), any());
    }
}
