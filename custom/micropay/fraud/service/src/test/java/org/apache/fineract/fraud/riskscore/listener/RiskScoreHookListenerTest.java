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
