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
package com.micropay.fineract.privacy.consent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConsentHistoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);

    private static ConsentRecord record(long id, ConsentStatus status, LocalDate date) {
        return new ConsentRecord(id, 2, "MARKETING_SMS", "Marketing by SMS", status, date, 7, "BRANCH_PAPER", "Branch, paper form", null,
                null, null, 1L, "mifos", null);
    }

    @Test
    void noRecordMeansNotGiven() {
        final ConsentHistory.Current current = ConsentHistory.current(List.of());
        assertEquals(ConsentHistory.NOT_RECORDED, current.status());
        assertFalse(current.given());
        assertNull(current.latest());
    }

    @Test
    void latestRecordIsInForceAndKeepsWhenItWasGiven() {
        final ConsentRecord given = record(1, ConsentStatus.GIVEN, LocalDate.of(2026, 1, 10));
        final ConsentRecord withdrawn = record(2, ConsentStatus.WITHDRAWN, LocalDate.of(2026, 6, 1));
        final ConsentHistory.Current now = ConsentHistory.current(List.of(given, withdrawn));
        assertEquals("WITHDRAWN", now.status());
        assertFalse(now.given());
        assertEquals(LocalDate.of(2026, 1, 10), now.givenOnDate());
        assertEquals(LocalDate.of(2026, 6, 1), now.withdrawnOnDate());

        final ConsentHistory.Current again = ConsentHistory
                .current(List.of(given, withdrawn, record(3, ConsentStatus.GIVEN, LocalDate.of(2026, 11, 2))));
        assertTrue(again.given());
        assertEquals(LocalDate.of(2026, 11, 2), again.givenOnDate());
        assertNull(again.withdrawnOnDate());
        assertEquals(3, again.latest().id());
    }

    @Test
    void onlyRealChangesInDateOrderAreRecorded() {
        final ConsentRecord given = record(1, ConsentStatus.GIVEN, LocalDate.of(2026, 11, 1));
        assertNull(ConsentHistory.refusal(null, ConsentStatus.GIVEN, TODAY, TODAY));
        assertEquals("not.given", ConsentHistory.refusal(null, ConsentStatus.WITHDRAWN, TODAY, TODAY));
        assertEquals("already.given", ConsentHistory.refusal(given, ConsentStatus.GIVEN, TODAY, TODAY));
        assertNull(ConsentHistory.refusal(given, ConsentStatus.WITHDRAWN, TODAY, TODAY));
        assertNull(ConsentHistory.refusal(given, ConsentStatus.WITHDRAWN, LocalDate.of(2026, 11, 1), TODAY));
        assertEquals("consentDate.before.last.change",
                ConsentHistory.refusal(given, ConsentStatus.WITHDRAWN, LocalDate.of(2026, 10, 31), TODAY));
        assertEquals("consentDate.in.future", ConsentHistory.refusal(null, ConsentStatus.GIVEN, TODAY.plusDays(1), TODAY));
        final ConsentRecord withdrawn = record(2, ConsentStatus.WITHDRAWN, TODAY);
        assertEquals("not.given", ConsentHistory.refusal(withdrawn, ConsentStatus.WITHDRAWN, TODAY, TODAY));
        assertNull(ConsentHistory.refusal(withdrawn, ConsentStatus.GIVEN, TODAY, TODAY));
    }

    @Test
    void purposesAreKnownByTheirKey() {
        assertEquals(ConsentPurpose.CREDIT_BUREAU_SHARING, ConsentPurpose.fromKey(" credit_bureau_sharing "));
        assertNull(ConsentPurpose.fromKey("NEWSLETTER"));
        assertTrue(ConsentPurpose.CORE_PROCESSING.informationOnly());
        assertFalse(ConsentPurpose.MARKETING_SMS.informationOnly());
    }
}
