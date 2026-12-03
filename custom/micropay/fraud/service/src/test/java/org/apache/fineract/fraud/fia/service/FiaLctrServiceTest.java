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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.fraud.fia.data.FiaReportStatus;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.apache.fineract.fraud.fia.data.StoredFiaReport;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings;
import org.apache.fineract.fraud.ruleset.service.FraudRuleSetReadService;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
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
class FiaLctrServiceTest {

    private static final BigDecimal THRESHOLD = new BigDecimal("20000000");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 2);
    private static final Long SYSTEM = 2L;

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private FiaReportRepository repository;
    @Mock
    private FiaTransactionReader transactionReader;

    @Mock
    private FraudRuleSetReadService ruleSets;

    private FiaLctrService underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
        final AppUser user = mock(AppUser.class);
        lenient().when(user.getId()).thenReturn(SYSTEM);
        lenient().when(context.authenticatedUser()).thenReturn(user);
        lenient().when(repository.headOffice()).thenReturn(Optional.empty());
        lenient().when(transactionReader.localCurrency()).thenReturn("UGX");
        lenient().when(ruleSets.inForce()).thenReturn(FraudRuleSettings.DEFAULTS);
        underTest = new FiaLctrService(context, repository, transactionReader, ruleSets);
    }

    @Test
    void theLargeCashSettingsComeFromTheFraudRulesInForce() {
        assertEquals(0, THRESHOLD.compareTo(underTest.settings().threshold()));
        assertEquals(FiaLctrService.Period.DAILY, underTest.settings().period());
        final JsonObject changes = JsonParser.parseString(
                "{\"amounts\":{\"reportingThreshold\":{\"UGX\":15000000}},\"largeCash\":{\"period\":\"WEEKLY\",\"aggregateDaily\":false,\"dueWorkingDays\":3}}")
                .getAsJsonObject();
        when(ruleSets.inForce()).thenReturn(FraudRuleSettings.DEFAULTS.with(changes));
        final FiaLctrService.Settings settings = underTest.settings();
        assertEquals(0, new BigDecimal("15000000").compareTo(settings.threshold()));
        assertEquals(FiaLctrService.Period.WEEKLY, settings.period());
        assertEquals(false, settings.aggregateDaily());
        assertEquals(3, settings.dueWorkingDays());
    }

    @Test
    void aTransactionAtTheThresholdIsReportedAndOneBelowIsNot() {
        final List<FiaTransactionData> lines = FiaLctrService
                .select(List.of(cash(1L, 10L, "IN", "20000000"), cash(2L, 11L, "IN", "19999999.99")), THRESHOLD, false);
        assertEquals(1, lines.size());
        assertEquals(1L, lines.get(0).transactionId());
        assertEquals(FiaTransactionData.BASIS_SINGLE, lines.get(0).basis());
    }

    @Test
    void aCustomersCashOnOneDayIsAddedUpByDirection() {
        final List<FiaTransactionData> cash = List.of(cash(1L, 10L, "IN", "12000000"), cash(2L, 10L, "IN", "9000000"),
                // withdrawals are counted apart from deposits
                cash(3L, 10L, "OUT", "15000000"),
                // another customer's cash does not count towards this one's
                cash(4L, 11L, "IN", "9000000"));
        final List<FiaTransactionData> lines = FiaLctrService.select(cash, THRESHOLD, true);
        assertEquals(List.of(1L, 2L), lines.stream().map(FiaTransactionData::transactionId).toList());
        assertTrue(lines.stream().allMatch(t -> FiaTransactionData.BASIS_AGGREGATE.equals(t.basis())));
        assertEquals(0, FiaLctrService.select(cash, THRESHOLD, false).size());
    }

    @Test
    void foreignCurrencyWithNoRateIsIncludedForReview() {
        final FiaTransactionData usd = new FiaTransactionData("SAVINGS", 5L, 10L, "000000001", DAY.toString(), "DEPOSIT", "IN",
                new BigDecimal("100"), "USD", null, "Cash", null, true, false, null, "Fraud Testone", null);
        final List<FiaTransactionData> lines = FiaLctrService.select(List.of(usd), THRESHOLD, true);
        assertEquals(FiaTransactionData.BASIS_NO_RATE, lines.get(0).basis());
    }

    @Test
    void theFirstRunMakesADraftForThePeriod() {
        when(repository.findLctr(DAY)).thenReturn(Optional.empty());
        when(transactionReader.cashBetween(DAY, DAY)).thenReturn(List.of(cash(1L, 10L, "IN", "25000000")));
        when(repository.nextReference(FiaReportType.LCTR, 2026)).thenReturn("LCTR-2026-0001");
        when(repository.insertLctr(eq("LCTR-2026-0001"), eq(DAY), eq(DAY), any(), eq(SYSTEM), any())).thenReturn(7L);

        final FiaLctrService.RunResult result = underTest.run(DAY);

        assertEquals("CREATED", result.outcome());
        assertEquals(1, result.lines());
        // due five working days after the day: Wednesday 2 December to Wednesday 9 December
        verify(repository).insertLctr(eq("LCTR-2026-0001"), eq(DAY), eq(DAY), eq(LocalDate.of(2026, 12, 9)), eq(SYSTEM), any());
        verify(repository).insertEvent(eq(7L), eq(FiaConstants.EVENT_BUILT), eq(null), eq(FiaReportStatus.DRAFT), anyString(), eq(SYSTEM),
                any());
    }

    @Test
    void nothingAtTheThresholdMakesNoReport() {
        when(repository.findLctr(DAY)).thenReturn(Optional.empty());
        when(transactionReader.cashBetween(DAY, DAY)).thenReturn(List.of(cash(1L, 10L, "IN", "1000")));
        assertEquals("NONE", underTest.run(DAY).outcome());
        verify(repository, never()).insertLctr(anyString(), any(), any(), any(), anyLong(), any());
    }

    @Test
    void aRunAgainRebuildsADraftAndKeepsExclusions() {
        when(repository.findLctr(DAY)).thenReturn(Optional.of(lctr(FiaReportStatus.DRAFT)));
        when(repository.transactions(7L)).thenReturn(List.of(cash(1L, 10L, "IN", "25000000").withExclusion(true, "Bank's own cash")));
        when(transactionReader.cashBetween(DAY, DAY))
                .thenReturn(List.of(cash(1L, 10L, "IN", "25000000"), cash(2L, 11L, "OUT", "30000000")));

        final FiaLctrService.RunResult result = underTest.run(DAY);

        assertEquals("REBUILT", result.outcome());
        @SuppressWarnings("unchecked")
        final ArgumentCaptor<List<FiaTransactionData>> saved = ArgumentCaptor.forClass(List.class);
        verify(repository).replaceTransactions(eq(7L), saved.capture());
        assertEquals(2, saved.getValue().size());
        assertTrue(saved.getValue().get(0).excluded());
        assertEquals("Bank's own cash", saved.getValue().get(0).excludeReason());
        assertTrue(!saved.getValue().get(1).excluded());
    }

    @Test
    void aRunAgainLeavesAnApprovedPeriodAlone() {
        for (FiaReportStatus status : List.of(FiaReportStatus.PENDING_APPROVAL, FiaReportStatus.APPROVED, FiaReportStatus.SUBMITTED)) {
            when(repository.findLctr(DAY)).thenReturn(Optional.of(lctr(status)));
            assertEquals("UNCHANGED", underTest.run(DAY).outcome());
        }
        verify(repository, never()).replaceTransactions(anyLong(), any());
        verify(transactionReader, never()).cashBetween(any(), any());
    }

    @Test
    void weeklyAndMonthlyPeriodsStartOnMondayAndTheFirst() {
        assertEquals(LocalDate.of(2026, 11, 30), FiaLctrService.Period.WEEKLY.start(DAY));
        assertEquals(LocalDate.of(2026, 12, 6), FiaLctrService.Period.WEEKLY.end(DAY));
        assertEquals(LocalDate.of(2026, 12, 1), FiaLctrService.Period.MONTHLY.start(DAY));
        assertEquals(LocalDate.of(2026, 12, 31), FiaLctrService.Period.MONTHLY.end(DAY));
    }

    private static StoredFiaReport lctr(FiaReportStatus status) {
        return new StoredFiaReport(7L, FiaReportType.LCTR, "LCTR-2026-0001", status, null, null, LocalDate.of(2026, 12, 9), null, null,
                SYSTEM, SYSTEM, null, null, 1, DAY, DAY);
    }

    private static FiaTransactionData cash(Long id, Long clientId, String direction, String amount) {
        return new FiaTransactionData("SAVINGS", id, clientId, "00000000" + clientId, DAY.toString(),
                "IN".equals(direction) ? "DEPOSIT" : "WITHDRAWAL", direction, new BigDecimal(amount), "UGX", new BigDecimal(amount), "Cash",
                null, true, false, null, "Customer " + clientId, null);
    }
}
