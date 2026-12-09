/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RiskScoreHookListenerTest {

    @Test
    void changesThatCanMoveTheScoreAreHandled() {
        assertTrue(RiskScoreHookListener.relevant("CLIENT", "UPDATE"));
        assertTrue(RiskScoreHookListener.relevant("CLIENT", "ACTIVATE"));
        assertTrue(RiskScoreHookListener.relevant("COMPLIANCEPROFILE", "UPDATE"));
        assertTrue(RiskScoreHookListener.relevant("CLIENTUBO", "CREATE"));
        assertTrue(RiskScoreHookListener.relevant("CLIENTBLACKLIST", "REMOVE"));
        assertTrue(RiskScoreHookListener.relevant("ADDRESS", "UPDATE"));
        assertFalse(RiskScoreHookListener.relevant("CLIENT", "DELETE"));
        assertFalse(RiskScoreHookListener.relevant("SAVINGSACCOUNT", "DEPOSIT"));
        assertFalse(RiskScoreHookListener.relevant("CLIENTRISKSIGNAL", "UPDATE"));
    }

    @Test
    void theCustomerComesFromTheResult() {
        assertEquals(Optional.of(7L), RiskScoreHookListener.clientId("CLIENTUBO",
                JsonParser.parseString("{\"clientId\": 7, \"response\": {}}").getAsJsonObject()));
        assertEquals(Optional.of(9L),
                RiskScoreHookListener.clientId("CLIENT", JsonParser.parseString("{\"response\": {\"resourceId\": 9}}").getAsJsonObject()));
        assertEquals(Optional.empty(), RiskScoreHookListener.clientId("CLIENTUBO",
                JsonParser.parseString("{\"response\": {\"resourceId\": 9}}").getAsJsonObject()));
    }
}
