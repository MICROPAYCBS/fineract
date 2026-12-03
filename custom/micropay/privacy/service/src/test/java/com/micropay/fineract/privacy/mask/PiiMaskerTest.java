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
package com.micropay.fineract.privacy.mask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class PiiMaskerTest {

    private static final Pattern REPORT = Pattern.compile("(?i).*(mobile|phone|e-?mail|birth|\\bdob\\b|national.?id|street).*");

    @Test
    void masksValuesKeepingTheLastFour() {
        assertEquals("0*****6789", PiiMasker.maskValue("0712456789"));
        assertEquals("****", PiiMasker.maskValue("12345"));
        assertTrue(PiiMasker.isMasked("0*****6789"));
        assertTrue(PiiMasker.isMasked("****"));
        assertFalse(PiiMasker.isMasked("0712456789"));
        assertFalse(PiiMasker.isMasked("a*b"));
        assertFalse(PiiMasker.isMasked("Plot 5, Kampala Road"));
    }

    @Test
    void masksAClientKeepingNamesAndAccountNumbers() {
        final JsonObject client = JsonParser
                .parseString("{\"id\":7,\"accountNo\":\"000000007\",\"displayName\":\"Jane Doe\","
                        + "\"mobileNo\":\"0712456789\",\"emailAddress\":\"jane.doe@example.com\",\"dateOfBirth\":[1990,5,2]}")
                .getAsJsonObject();
        PiiMasker.maskClientData(client);
        assertEquals("Jane Doe", client.get("displayName").getAsString());
        assertEquals("000000007", client.get("accountNo").getAsString());
        assertEquals("0*****6789", client.get("mobileNo").getAsString());
        assertEquals("j***************.com", client.get("emailAddress").getAsString());
        assertTrue(client.get("dateOfBirth").isJsonNull());
        assertEquals(1990, client.get("dateOfBirthYear").getAsInt());
        assertEquals("[\"mobileNo\",\"emailAddress\",\"dateOfBirth\"]", client.get("maskedFields").toString());
    }

    @Test
    void masksNestedListsIdentifiersAddressesAndBankAccounts() {
        final JsonElement data = JsonParser
                .parseString("{\"clientId\":3,\"otherBankAccounts\":[{\"bankName\":\"Stanbic\",\"accountNumber\":"
                        + "\"9030012345678\"}],\"identifiers\":[{\"documentKey\":\"CM90012345ABCD\",\"documentType\":{\"name\":\"National ID\"}}],"
                        + "\"addresses\":[{\"street\":\"Plot 5 Kampala Road\",\"countyDistrict\":\"Kampala\",\"dateOfBirth\":\"02 May 1985\"}]}");
        PiiMasker.maskClientData(data);
        final JsonObject o = data.getAsJsonObject();
        assertEquals("Stanbic", o.getAsJsonArray("otherBankAccounts").get(0).getAsJsonObject().get("bankName").getAsString());
        assertEquals("9********5678", o.getAsJsonArray("otherBankAccounts").get(0).getAsJsonObject().get("accountNumber").getAsString());
        assertEquals("C*********ABCD", o.getAsJsonArray("identifiers").get(0).getAsJsonObject().get("documentKey").getAsString());
        final JsonObject address = o.getAsJsonArray("addresses").get(0).getAsJsonObject();
        assertEquals("Kampala", address.get("countyDistrict").getAsString());
        assertEquals("P**************Road", address.get("street").getAsString());
        assertEquals(1985, address.get("dateOfBirthYear").getAsInt());
    }

    @Test
    void masksOnlyTheClientsOfAListTheUserMayNotSee() {
        final JsonElement page = JsonParser.parseString("{\"totalFilteredRecords\":2,\"pageItems\":[{\"id\":1,\"mobileNo\":\"0712456789\"},"
                + "{\"id\":2,\"mobileNo\":\"0772000111\"}]}");
        PiiMasker.maskClientList(page, id -> id != 2);
        assertEquals("0*****6789",
                page.getAsJsonObject().getAsJsonArray("pageItems").get(0).getAsJsonObject().get("mobileNo").getAsString());
        assertEquals("0772000111",
                page.getAsJsonObject().getAsJsonArray("pageItems").get(1).getAsJsonObject().get("mobileNo").getAsString());
    }

    @Test
    void masksReportColumnsInGenericResultSetsRowsAndCsv() {
        final JsonElement report = JsonParser.parseString("{\"columnHeaders\":[{\"columnName\":\"Name\"},{\"columnName\":\"Mobile No\"},"
                + "{\"columnName\":\"Date of Birth\"}],\"data\":[{\"row\":[\"Jane\",\"0712456789\",\"1990-05-02\"]}]}");
        final Set<String> columns = PiiMasker.maskColumns(report, h -> REPORT.matcher(h).matches());
        assertEquals(Set.of("Mobile No", "Date of Birth"), columns);
        assertEquals("[\"Jane\",\"0*****6789\",\"1990-**-**\"]",
                report.getAsJsonObject().getAsJsonArray("data").get(0).getAsJsonObject().get("row").toString());

        final JsonElement rows = JsonParser.parseString("[{\"client_id\":1,\"alt_phone\":\"0712456789\"}]");
        PiiMasker.maskColumns(rows, c -> c.equals("alt_phone"));
        assertEquals("0*****6789", rows.getAsJsonArray().get(0).getAsJsonObject().get("alt_phone").getAsString());

        final Set<String> csvColumns = new LinkedHashSet<>();
        final String csv = PiiMasker.maskCsv("Name,Mobile No,Street\r\n\"Doe, Jane\",0712456789,\"Plot 5, Road\"\r\n",
                h -> REPORT.matcher(h).matches(), csvColumns);
        assertEquals("Name,Mobile No,Street\r\n\"Doe, Jane\",0*****6789,P*******Road\r\n", csv);
        assertEquals(Set.of("Mobile No", "Street"), csvColumns);
    }
}
