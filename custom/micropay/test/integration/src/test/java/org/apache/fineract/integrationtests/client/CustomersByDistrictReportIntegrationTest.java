/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.micropay.fineract.integrationtests.MicropayClientHelper;
import feign.Response;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.fineract.client.models.ClientAddressRequest;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostCodeValuesDataRequest;
import org.apache.fineract.client.models.PostOfficesRequest;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

/** The report "Customers by district", on a branch of its own so that other tests' customers do not count. */
public class CustomersByDistrictReportIntegrationTest extends FeignIntegrationTest {

    @Test
    void customersAreCountedByTheDistrictOfTheirAddress() throws IOException {
        final Long branch = ok(() -> fineractClient().offices()
                .createOffice(new PostOfficesRequest().parentId(1L).name(Utils.uniqueRandomStringGenerator("O_", 9))
                        .openingDate(LocalDate.of(2007, 7, 1)).dateFormat("yyyy-MM-dd").locale("en")))
                .getOfficeId();
        final Long addressType = ok(() -> fineractClient().codeValues().createCodeValueByCodeName("ADDRESS_TYPE",
                new PostCodeValuesDataRequest().name(Utils.uniqueRandomStringGenerator("IT_", 8)).position(1).isActive(true)))
                .getSubResourceId();
        address(customer(branch), addressType, "Masindi");
        final Long two = customer(branch);
        address(two, addressType, "Masindi");
        address(two, addressType, "Hoima");
        customer(branch);

        Assertions.assertThat(report(branch)).containsExactlyInAnyOrderEntriesOf(Map.of("Masindi", 2, "Hoima", 1, "Not recorded", 1));
    }

    private Long customer(final Long branch) {
        final PostClientsRequest request = ClientRequestBuilders.defaultClient();
        request.setOfficeId(branch);
        return MicropayClientHelper.createClient(request).getClientId();
    }

    private void address(final Long clientId, final Long addressType, final String district) {
        ok(() -> fineractClient().clientsAddress().createClientAddress(clientId,
                new ClientAddressRequest().addressLine1("Pakanyi").city(district).countyDistrict("Buruuli").isActive(true), addressType));
    }

    private Map<String, Integer> report(final Long branch) throws IOException {
        final Map<String, Integer> customers = new LinkedHashMap<>();
        try (Response response = fineractClient().runReports().runReportGetFile("Customers by district",
                Map.of("R_officeId", branch.toString(), "genericResultSet", "false")); InputStream body = response.body().asInputStream()) {
            Assertions.assertThat(response.status()).isEqualTo(200);
            for (JsonNode row : new ObjectMapper().readTree(body)) {
                customers.put(row.get("District").asText(), row.get("Customers").asInt());
            }
        }
        return customers;
    }
}
