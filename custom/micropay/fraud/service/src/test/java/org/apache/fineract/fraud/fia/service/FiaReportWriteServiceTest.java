/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.fraud.fia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.fraud.fia.data.FiaAlertData;
import org.apache.fineract.fraud.fia.data.FiaPartyData;
import org.apache.fineract.fraud.fia.data.FiaReportStatus;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.apache.fineract.fraud.fia.data.StoredFiaReport;
import org.apache.fineract.fraud.fia.goaml.FiaGoAmlSettings;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FiaReportWriteServiceTest {

    private static final Long PREPARER = 1L;
    private static final Long APPROVER = 2L;
    private static final Long REPORT = 9L;
    private static final Long CLIENT = 3L;
    private static final String GROUNDS = "Five cash deposits of UGX 19.5m in two days, just under the reporting threshold.";

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private FiaReportRepository repository;
    @Mock
    private FiaTransactionReader transactionReader;
    @Mock
    private FiaPartyReader partyReader;

    private AppUser user;
    private FiaReportWriteService underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
        user = mock(AppUser.class);
        lenient().when(context.authenticatedUser()).thenReturn(user);
        final FiaGoAmlSettings settings = new FiaGoAmlSettings("RE-1", "", "E", "STR", "LCTR", "UGX", "Micropay", "", "K", "A", "CASH",
                "TRANSFER", "", Map.of(), Map.of(), Map.of(), Map.of(), "");
        underTest = new FiaReportWriteService(context, repository, new FiaReportDataValidator(new FromJsonHelper()), transactionReader,
                partyReader, settings, 2);
    }

    @Test
    void aReportIsApprovedOnlyByAUserWhoDidNotPrepareIt() {
        signedIn(PREPARER);
        when(repository.find(REPORT)).thenReturn(Optional.of(report(FiaReportStatus.PENDING_APPROVAL, PREPARER, PREPARER, PREPARER)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.approve(REPORT, command("{}")));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.reject(REPORT, command("{\"reason\": \"No\"}")));

        // someone else edited it: the last editor cannot approve either
        signedIn(APPROVER);
        when(repository.find(REPORT)).thenReturn(Optional.of(report(FiaReportStatus.PENDING_APPROVAL, PREPARER, APPROVER, PREPARER)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.approve(REPORT, command("{}")));
        verify(repository, never()).markApproved(anyLong(), anyLong(), any(), anyString(), anyString());
    }

    @Test
    void approvalStoresTheXmlWithItsHash() {
        signedIn(APPROVER);
        when(repository.find(REPORT)).thenReturn(Optional.of(report(FiaReportStatus.PENDING_APPROVAL, PREPARER, PREPARER, PREPARER)));
        when(partyReader.read(CLIENT)).thenReturn(Optional.of(new FiaPartyData(CLIENT, "000000003", false, "Brian", null, "Okello", null,
                "1985-11-20", "Male", "Uganda", null, null, "Head Office", null, null, List.of(), List.of())));
        when(repository.transactions(REPORT)).thenReturn(List.of(new FiaTransactionData("SAVINGS", 41L, CLIENT, "000000011", "2026-12-01",
                "DEPOSIT", "IN", new BigDecimal("19500000"), "UGX", new BigDecimal("19500000"), "Cash", null, true, false, null)));
        when(repository.alerts(REPORT)).thenReturn(
                List.of(new FiaAlertData(5L, Map.of("reasons", List.of(Map.of("code", "STRUCTURING", "detail", "Just under"))))));
        when(repository.userNames(APPROVER)).thenReturn(Optional.of(new String[] { "Mary", "Approver", null }));

        final var result = underTest.approve(REPORT, command("{\"note\": \"Agreed\"}"));

        final ArgumentCaptor<String> xml = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(repository).markApproved(eq(REPORT), eq(APPROVER), any(), xml.capture(), hash.capture());
        assertTrue(xml.getValue().contains("<entity_reference>STR-2026-0001</entity_reference>"));
        assertTrue(xml.getValue().contains("<first_name>Mary</first_name>"));
        assertEquals(FiaReportWriteService.sha256(xml.getValue()), hash.getValue());
        assertEquals(64, hash.getValue().length());
        assertEquals(hash.getValue(), result.getChanges().get("payloadSha256"));
        verify(repository).insertEvent(eq(REPORT), eq(FiaConstants.EVENT_APPROVED), eq(FiaReportStatus.PENDING_APPROVAL),
                eq(FiaReportStatus.APPROVED), eq("Agreed"), eq(APPROVER), any());
    }

    @Test
    void approvalIsRefusedWhenAForeignAmountHasNoLocalValue() {
        signedIn(APPROVER);
        when(repository.find(REPORT)).thenReturn(Optional.of(report(FiaReportStatus.PENDING_APPROVAL, PREPARER, PREPARER, PREPARER)));
        when(partyReader.read(CLIENT)).thenReturn(Optional.of(new FiaPartyData(CLIENT, "000000003", false, "Brian", null, "Okello", null,
                null, null, null, null, null, "Head Office", null, null, List.of(), List.of())));
        when(repository.transactions(REPORT)).thenReturn(List.of(new FiaTransactionData("SAVINGS", 42L, CLIENT, "000000012", "2026-12-01",
                "DEPOSIT", "IN", BigDecimal.TEN, "EUR", null, null, null, false, false, null)));
        when(repository.userNames(APPROVER)).thenReturn(Optional.empty());
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.approve(REPORT, command("{}")));
        verify(repository, never()).markApproved(anyLong(), anyLong(), any(), anyString(), anyString());
    }

    @Test
    void aRateRecordedAfterTheReportWasSentCountsOnApproval() {
        signedIn(APPROVER);
        when(repository.find(REPORT)).thenReturn(Optional.of(report(FiaReportStatus.PENDING_APPROVAL, PREPARER, PREPARER, PREPARER)));
        when(partyReader.read(CLIENT)).thenReturn(Optional.of(new FiaPartyData(CLIENT, "000000003", false, "Brian", null, "Okello", null,
                "1985-11-20", "Male", "Uganda", null, null, "Head Office", null, null, List.of(), List.of())));
        when(repository.transactions(REPORT)).thenReturn(List.of(new FiaTransactionData("SAVINGS", 42L, CLIENT, "000000012", "2026-12-01",
                "DEPOSIT", "IN", new BigDecimal("5000"), "USD", null, null, null, false, false, null)));
        when(transactionReader.toLocal(new BigDecimal("5000"), "USD", java.time.LocalDate.parse("2026-12-01")))
                .thenReturn(new BigDecimal("18500000.00"));
        when(repository.userNames(APPROVER)).thenReturn(Optional.empty());

        underTest.approve(REPORT, command("{}"));

        verify(repository).updateAmountLocal(REPORT, "SAVINGS", 42L, new BigDecimal("18500000.00"));
        verify(repository).markApproved(eq(REPORT), eq(APPROVER), any(), anyString(), anyString());
    }

    @Test
    void approvedAndSubmittedReportsCannotChangeOrBeDeleted() {
        signedIn(PREPARER);
        for (FiaReportStatus status : List.of(FiaReportStatus.PENDING_APPROVAL, FiaReportStatus.APPROVED, FiaReportStatus.SUBMITTED)) {
            when(repository.find(REPORT)).thenReturn(Optional.of(report(status, PREPARER, PREPARER, PREPARER)));
            assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.update(REPORT, command("{\"grounds\": \"x\"}")));
            assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.delete(REPORT, command("{}")));
        }
        verify(repository, never()).updateContent(anyLong(), any(), any(), any(), any(), any(), anyLong(), any());
        verify(repository, never()).delete(anyLong());
    }

    @Test
    void onlyAnApprovedReportIsMarkedSubmitted() {
        signedIn(PREPARER);
        when(repository.find(REPORT)).thenReturn(Optional.of(report(FiaReportStatus.PENDING_APPROVAL, PREPARER, PREPARER, PREPARER)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.markSubmitted(REPORT, command(submitted("2026-12-03"))));

        when(repository.find(REPORT)).thenReturn(Optional.of(report(FiaReportStatus.APPROVED, PREPARER, PREPARER, PREPARER)));
        // before the approval date
        assertThrows(PlatformApiDataValidationException.class, () -> underTest.markSubmitted(REPORT, command(submitted("2026-11-01"))));
        underTest.markSubmitted(REPORT, command(submitted("2026-12-03")));
        verify(repository).markSubmitted(REPORT, "FIA/2026/0042", LocalDate.of(2026, 12, 3), PREPARER);
    }

    @Test
    void aReportNeedsGroundsBeforeItIsSentForApproval() {
        signedIn(PREPARER);
        when(repository.find(REPORT))
                .thenReturn(Optional.of(new StoredFiaReport(REPORT, FiaReportType.STR, "STR-2026-0001", FiaReportStatus.DRAFT, CLIENT,
                        LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3), "Too short", null, PREPARER, PREPARER, null, null, 1)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.submit(REPORT, command("{}")));
        verify(repository, never()).markSentForApproval(anyLong(), anyLong(), any());
    }

    @Test
    void aTransactionOfAnotherCustomerIsRefused() {
        signedIn(PREPARER);
        when(repository.clientExists(CLIENT)).thenReturn(true);
        when(repository.clientOffice(CLIENT)).thenReturn(Optional.of(1L));
        when(repository.nextReference(eq(FiaReportType.STR), anyInt())).thenReturn("STR-2026-0001");
        when(repository.insert(any(), any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(REPORT);
        when(transactionReader.find("SAVINGS", 77L)).thenReturn(Optional.of(new FiaTransactionData("SAVINGS", 77L, 99L, "000000099",
                "2026-12-01", "DEPOSIT", "IN", BigDecimal.ONE, "UGX", BigDecimal.ONE, null, null, false, false, null)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.create(command(
                "{\"clientId\": 3, \"grounds\": \"g\", " + "\"transactions\": [{\"accountType\": \"SAVINGS\", \"transactionId\": 77}]}")));
    }

    @Test
    void largeCashReportsAreNotMadeByHand() {
        signedIn(PREPARER);
        assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.create(command("{\"reportType\": \"LCTR\", \"clientId\": 3}")));
    }

    @Test
    void aLargeCashReportIsSentWithoutGroundsAndApprovedWithEachCustomer() {
        signedIn(PREPARER);
        when(repository.find(REPORT)).thenReturn(Optional.of(lctr(FiaReportStatus.DRAFT, 99L, 99L, null)));
        underTest.submit(REPORT, command("{}"));
        verify(repository).markSentForApproval(eq(REPORT), eq(PREPARER), any());

        signedIn(APPROVER);
        when(repository.find(REPORT)).thenReturn(Optional.of(lctr(FiaReportStatus.PENDING_APPROVAL, 99L, 99L, PREPARER)));
        when(repository.transactions(REPORT)).thenReturn(List.of(
                new FiaTransactionData("SAVINGS", 41L, CLIENT, "000000011", "2026-12-01", "DEPOSIT", "IN", new BigDecimal("25000000"),
                        "UGX", new BigDecimal("25000000"), "Cash", null, true, false, null, "Brian Okello",
                        FiaTransactionData.BASIS_SINGLE),
                new FiaTransactionData("LOAN", 51L, 4L, "000000021", "2026-12-01", "DISBURSEMENT", "OUT", new BigDecimal("30000000"), "UGX",
                        new BigDecimal("30000000"), "Cash", null, true, false, null, "Ann Akello", FiaTransactionData.BASIS_SINGLE),
                // an excluded line needs no customer details
                new FiaTransactionData("SAVINGS", 61L, 5L, "000000031", "2026-12-01", "DEPOSIT", "IN", new BigDecimal("40000000"), "UGX",
                        new BigDecimal("40000000"), "Cash", null, true, true, "Branch vault top-up", "Teller",
                        FiaTransactionData.BASIS_SINGLE)));
        when(partyReader.read(CLIENT)).thenReturn(Optional.of(new FiaPartyData(CLIENT, "000000003", false, "Brian", null, "Okello", null,
                null, "Male", "Uganda", null, null, "Head Office", null, null, List.of(), List.of())));
        when(partyReader.read(4L)).thenReturn(Optional.of(new FiaPartyData(4L, "000000004", false, "Ann", null, "Akello", null, null,
                "Female", "Uganda", null, null, "Gulu Branch", null, null, List.of(), List.of())));
        when(repository.userNames(APPROVER)).thenReturn(Optional.empty());

        underTest.approve(REPORT, command("{}"));

        final ArgumentCaptor<String> xml = ArgumentCaptor.forClass(String.class);
        verify(repository).markApproved(eq(REPORT), eq(APPROVER), any(), xml.capture(), anyString());
        assertTrue(xml.getValue().contains("<report_code>LCTR</report_code>"));
        assertTrue(xml.getValue().contains("<first_name>Brian</first_name>"));
        assertTrue(xml.getValue().contains("<first_name>Ann</first_name>"));
        assertTrue(xml.getValue().contains("<transaction_location>Gulu Branch</transaction_location>"));
        assertTrue(!xml.getValue().contains("SAVINGS-61"));
        verify(partyReader, never()).read(5L);
    }

    @Test
    void aLargeCashReportChangesOnlyByExcludingLines() {
        signedIn(PREPARER);
        when(repository.find(REPORT)).thenReturn(Optional.of(lctr(FiaReportStatus.REJECTED, 99L, 99L, PREPARER)));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.update(REPORT, command("{\"grounds\": \"x\"}")));
        assertThrows(GeneralPlatformDomainRuleException.class, () -> underTest.delete(REPORT, command("{}")));
        // excluding needs a reason
        assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.exclude(REPORT, command("{\"accountType\": \"SAVINGS\", \"transactionId\": 41, \"excluded\": true}")));

        when(repository.setExclusion(REPORT, "SAVINGS", 41L, true, "Own cash")).thenReturn(true);
        underTest.exclude(REPORT,
                command("{\"accountType\": \"savings\", \"transactionId\": 41, \"excluded\": true, \"reason\": \"Own cash\"}"));
        verify(repository).markChanged(eq(REPORT), eq(PREPARER), any());
        verify(repository).insertEvent(eq(REPORT), eq(FiaConstants.EVENT_UPDATED), eq(FiaReportStatus.REJECTED), eq(FiaReportStatus.DRAFT),
                eq("Excluded savings transaction 41: Own cash"), eq(PREPARER), any());

        // a line the report does not have
        when(repository.setExclusion(REPORT, "LOAN", 99L, false, null)).thenReturn(false);
        assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.exclude(REPORT, command("{\"accountType\": \"LOAN\", \"transactionId\": 99, \"excluded\": false}")));

        // not once it is waiting for approval
        when(repository.find(REPORT)).thenReturn(Optional.of(lctr(FiaReportStatus.PENDING_APPROVAL, 99L, 99L, PREPARER)));
        assertThrows(GeneralPlatformDomainRuleException.class,
                () -> underTest.exclude(REPORT, command("{\"accountType\": \"SAVINGS\", \"transactionId\": 41, \"excluded\": false}")));
    }

    private static StoredFiaReport lctr(FiaReportStatus status, Long createdBy, Long lastModifiedBy, Long sentBy) {
        return new StoredFiaReport(REPORT, FiaReportType.LCTR, "LCTR-2026-0001", status, null, null, LocalDate.of(2026, 12, 8), null, null,
                createdBy, lastModifiedBy, sentBy, null, 1, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1));
    }

    private static int anyInt() {
        return org.mockito.ArgumentMatchers.anyInt();
    }

    private void signedIn(Long userId) {
        when(user.getId()).thenReturn(userId);
    }

    private static StoredFiaReport report(FiaReportStatus status, Long createdBy, Long lastModifiedBy, Long sentBy) {
        return new StoredFiaReport(REPORT, FiaReportType.STR, "STR-2026-0001", status, CLIENT, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 3), GROUNDS, "Monitoring the account", createdBy, lastModifiedBy, sentBy,
                status == FiaReportStatus.APPROVED ? LocalDate.of(2026, 12, 2) : null, 1);
    }

    private static String submitted(String date) {
        return "{\"fiaReference\": \"FIA/2026/0042\", \"submittedOn\": \"" + date
                + "\", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}";
    }

    private static JsonCommand command(String json) {
        return JsonCommand.fromJsonElement(null, JsonParser.parseString(json), new FromJsonHelper());
    }
}
