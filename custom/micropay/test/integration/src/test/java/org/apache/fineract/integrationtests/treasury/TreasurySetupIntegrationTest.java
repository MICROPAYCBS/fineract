/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.treasury;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.models.CommandProcessingResult;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignSavingsProductHelper;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Onboarding against the real database: a SACCO's template puts its rule set, limits and roles in place and applying it
 * again changes nothing; and an e-money product sits in one category only.
 */
public class TreasurySetupIntegrationTest extends FeignIntegrationTest {

    /** The endpoints read and written as plain JSON. */
    interface SetupCommands {

        @RequestLine("POST /v1/treasury/setup?command=apply-template&clientType={clientType}")
        @Headers("Content-Type: application/json")
        CommandProcessingResult apply(@Param("clientType") String clientType, Map<String, Object> body);

        @RequestLine("GET /v1/treasury/setup/checklist")
        Map<String, Object> checklist();

        @RequestLine("GET /v1/treasury/settings/tenant")
        Map<String, Object> setting();

        @RequestLine("PUT /v1/treasury/settings/tenant")
        @Headers("Content-Type: application/json")
        CommandProcessingResult updateSetting(Map<String, Object> body);
    }

    @Test
    void aSaccosTemplateIsPutInPlaceOnce() {
        final Object before = ok(() -> commands().setting()).get("clientType");
        try {
            // maker-checker is left alone: the other tests write to treasury directly
            final Map<String, Object> body = Map.of("enableMakerChecker", false);
            ok(() -> commands().apply("SACCO_MFI", body));
            Assertions.assertThat(status("CLIENT_TYPE")).isEqualTo("DONE");
            Assertions.assertThat(status("TEMPLATE_RULE_SET")).isEqualTo("DONE");
            Assertions.assertThat(status("ROLES")).isEqualTo("DONE");
            Assertions.assertThat(item("REGULATORY_LIMITS").get("detail").toString()).contains("of 5 active")
                    .contains("SACCO_LIQUIDITY_MIN");

            final Map<String, Object> again = ok(() -> commands().apply("SACCO_MFI", body)).getChanges();
            Assertions.assertThat(again.get("limitsCreated")).isEqualTo(List.of());
            Assertions.assertThat(again.get("rolesCreated")).isEqualTo(List.of());
            Assertions.assertThat(((Map<?, ?>) again.get("ruleSet")).get("action")).isIn("DRAFT_KEPT", "ALREADY_DEFAULT");
        } finally {
            // sent raw, since the client leaves a null out
            FeignRawHttpHelper.put("/treasury/settings/tenant",
                    "{\"clientType\": " + (before == null ? "null" : "\"" + before + "\"") + "}");
        }
    }

    @Test
    void anEMoneyProductSitsInOneCategoryOnly() {
        final Map<String, Object> before = ok(() -> commands().setting());
        final long product = new FeignSavingsProductHelper(fineractClient()).createDefaultSavingsProduct().getResourceId();
        try {
            ok(() -> commands().updateSetting(Map.of("emoneyCustomerProductIds", List.of(product), "emoneyAgentProductIds", List.of(),
                    "emoneyOtherProductIds", List.of())));
            Assertions.assertThat(fail(() -> commands().updateSetting(Map.of("emoneyAgentProductIds", List.of(product)))).getResponseBody())
                    .contains("emoney.product.in.two.categories");
            Assertions.assertThat((List<?>) ok(() -> commands().setting()).get("emoneyAgentProductIds")).isEmpty();
            ok(() -> commands().updateSetting(Map.of("emoneyCustomerProductIds", List.of(), "emoneyAgentProductIds", List.of(product))));
            Assertions.assertThat((List<?>) ok(() -> commands().setting()).get("emoneyAgentProductIds")).hasSize(1);
        } finally {
            ok(() -> commands()
                    .updateSetting(Map.of("emoneyCustomerProductIds", ids(before, "emoneyCustomerProductIds"), "emoneyAgentProductIds",
                            ids(before, "emoneyAgentProductIds"), "emoneyOtherProductIds", ids(before, "emoneyOtherProductIds"))));
        }
    }

    private static Object ids(final Map<String, Object> setting, final String name) {
        return setting.getOrDefault(name, List.of());
    }

    private Object status(final String code) {
        return item(code).get("status");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> item(final String code) {
        return ((List<Map<String, Object>>) ok(() -> commands().checklist()).get("items")).stream().filter(i -> code.equals(i.get("code")))
                .findFirst().orElseThrow();
    }

    private SetupCommands commands() {
        return fineractClient().create(SetupCommands.class);
    }
}
