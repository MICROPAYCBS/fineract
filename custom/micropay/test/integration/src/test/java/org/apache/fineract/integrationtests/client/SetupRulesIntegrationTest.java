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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micropay.fineract.integrationtests.MicropayClientHelper;
import java.time.LocalDate;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRawHttpHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

/** Rules that depend on the real database: records in use, duplicates, and definitions that are written again. */
public class SetupRulesIntegrationTest extends FeignIntegrationTest {

    private static final String DATES = "\"locale\": \"en\", \"dateFormat\": \"yyyy-MM-dd\"";

    @Test
    void aRecordInUseIsNotDeletedAndSaysWhy() {
        final long sector = id(
                FeignRawHttpHelper.post("/sectors", "{\"sectorCode\": \"" + code() + "\", \"sectorName\": \"s\", \"status\": \"ACTIVE\"}"));
        final long industry = id(FeignRawHttpHelper.post("/industries",
                "{\"industryCode\": \"" + code() + "\", \"industryName\": \"i\", \"sectorId\": " + sector + "}"));
        assertThatThrownBy(() -> FeignRawHttpHelper.delete("/sectors/" + sector)).hasMessageContaining("error.msg.sector.in.use");
        FeignRawHttpHelper.delete("/industries/" + industry);
        FeignRawHttpHelper.delete("/sectors/" + sector);
    }

    @Test
    void aDuplicateClientAccountNumberIsNamed() {
        final Long office = new FeignOfficeHelper(fineractClient()).createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
        final Long first = MicropayClientHelper.createClient(ClientRequestBuilders.defaultClient().officeId(office)).getClientId();
        final Long second = MicropayClientHelper.createClient(ClientRequestBuilders.defaultClient().officeId(office)).getClientId();
        final String taken = JsonParser.parseString(FeignRawHttpHelper.get("/clients/" + first)).getAsJsonObject().get("accountNo")
                .getAsString();
        assertThatThrownBy(() -> FeignRawHttpHelper.put("/clients/" + second, "{\"accountNo\": \"" + taken + "\"}"))
                .hasMessageContaining("error.msg.client.duplicate.accountNo");
    }

    @Test
    void aWorkflowDefinitionCanBeChangedAndKeepItsStages() {
        final String definition = "{\"taskPermissionCode\": \"CREATE_CLIENT\", \"name\": \"" + code() + "\", \"stages\": [{\"stageCode\": "
                + "\"A\", \"stageType\": \"APPROVAL\", \"requiredApprovals\": 1, \"actions\": [\"APPROVE\", \"REJECT\"]}]}";
        final long id = id(FeignRawHttpHelper.post("/workflow-definitions", definition));
        FeignRawHttpHelper.put("/workflow-definitions/" + id, definition.replace("\"requiredApprovals\": 1", "\"requiredApprovals\": 2"));
        assertThat(FeignRawHttpHelper.get("/workflow-definitions/" + id).replace(" ", "")).contains("\"requiredApprovals\":2");
        FeignRawHttpHelper.delete("/workflow-definitions/" + id);
    }

    @Test
    void aLoanProductCannotCloseBeforeItStarts() {
        final long product = id(FeignRawHttpHelper.post("/loanproducts", "{\"name\": \"" + code() + "\", \"shortName\": \""
                + Utils.uniqueRandomStringGenerator("", 4) + "\", \"currencyCode\": \"USD\", \"digitsAfterDecimal\": 2, "
                + "\"inMultiplesOf\": 0, \"principal\": 1000, \"interestRateFrequencyType\": 2, \"daysInMonthType\": 30, "
                + "\"daysInYearType\": 360, \"isInterestRecalculationEnabled\": false, \"accountingRule\": 1, \"numberOfRepayments\": 4, "
                + "\"repaymentEvery\": 1, \"repaymentFrequencyType\": 2, \"interestRatePerPeriod\": 1, \"amortizationType\": 1, "
                + "\"interestType\": 1, \"interestCalculationPeriodType\": 1, \"startDate\": \"2024-01-10\", "
                + "\"transactionProcessingStrategyCode\": \"mifos-standard-strategy\", " + DATES + "}"));
        assertThatThrownBy(() -> FeignRawHttpHelper.put("/loanproducts/" + product, "{\"closeDate\": \"2023-01-01\", " + DATES + "}"))
                .hasMessageContaining("close.date.cannot.be.before.start.date");
        FeignRawHttpHelper.put("/loanproducts/" + product, "{\"closeDate\": \"2030-01-01\", " + DATES + "}");
    }

    @Test
    void textInADatatableComesBackAsItWasTyped() {
        final String table = "it_text_" + Utils.uniqueRandomStringGenerator("", 6).toLowerCase();
        FeignRawHttpHelper.post("/datatables",
                "{\"datatableName\": \"" + table + "\", \"apptableName\": \"m_office\", "
                        + "\"entitySubType\": \"\", \"multiRow\": false, \"columns\": [{\"name\": \"note\", \"type\": \"Text\", "
                        + "\"mandatory\": false}]}");
        FeignRawHttpHelper.post("/datatables/" + table + "/1", "{\"note\": \"one\\ntwo \\\"q\\\" back\\\\slash\"}");
        final String read = FeignRawHttpHelper.get("/datatables/" + table + "/1");
        assertThat(JsonParser.parseString(read).getAsJsonArray().get(0).getAsJsonObject().get("note").getAsString())
                .isEqualTo("one\ntwo \"q\" back\\slash");
        FeignRawHttpHelper.delete("/datatables/" + table + "/1");
        FeignRawHttpHelper.delete("/datatables/" + table);
    }

    @Test
    void aTreasuryValueOfTheWrongShapeIsABadRequest() {
        assertThatThrownBy(() -> FeignRawHttpHelper.post("/treasury/ladder-items", "{\"name\": {}}")).hasMessageContaining("HTTP 400");
        assertThatThrownBy(() -> FeignRawHttpHelper.post("/treasury/ladder-items", "{\"officeId\": \"abc\"}"))
                .hasMessageContaining("HTTP 400");
    }

    @Test
    void aNullClearsAnOptionalValueOfReferenceData() {
        final long parent = id(FeignRawHttpHelper.post("/sectors", "{\"sectorCode\": \"" + code() + "\", \"sectorName\": \"p\"}"));
        final long sector = id(FeignRawHttpHelper.post("/sectors",
                "{\"sectorCode\": \"" + code() + "\", \"sectorName\": \"s\", " + "\"riskLevel\": \"LOW\", \"parentId\": " + parent + "}"));
        FeignRawHttpHelper.put("/sectors/" + sector, "{\"parentId\": null, \"sectorName\": null}");
        final JsonObject saved = read("/sectors/" + sector);
        assertThat(isEmpty(saved, "parentId")).isTrue();
        assertThat(saved.get("riskLevel").getAsString()).as("not sent").isEqualTo("LOW");
        assertThat(saved.get("sectorName").getAsString()).as("a sector always has a name").isEqualTo("s");
        FeignRawHttpHelper.delete("/sectors/" + sector);
        FeignRawHttpHelper.delete("/sectors/" + parent);

        final long industry = id(FeignRawHttpHelper.post("/industries",
                "{\"industryCode\": \"" + code() + "\", \"industryName\": \"i\", \"exposureLimit\": 100.5}"));
        FeignRawHttpHelper.put("/industries/" + industry, "{\"exposureLimit\": null}");
        assertThat(isEmpty(read("/industries/" + industry), "exposureLimit")).isTrue();
        FeignRawHttpHelper.delete("/industries/" + industry);

        final long customerClass = id(FeignRawHttpHelper.post("/customerclasses",
                "{\"classCode\": \"" + code() + "\", \"className\": \"c\", \"legalFormId\": 1, \"minAge\": 18, \"maxAge\": 30}"));
        assertThatThrownBy(() -> FeignRawHttpHelper.put("/customerclasses/" + customerClass, "{\"legalFormId\": 2}"))
                .hasMessageContaining("not.supported.for.entity.legal.form");
        FeignRawHttpHelper.put("/customerclasses/" + customerClass, "{\"legalFormId\": 2, \"minAge\": null, \"maxAge\": null}");
        assertThat(read("/customerclasses/" + customerClass).get("legalFormId").getAsInt()).isEqualTo(2);
        FeignRawHttpHelper.delete("/customerclasses/" + customerClass);
    }

    @Test
    void onlyKnownRiskLevelsAreAccepted() {
        final String start = "{\"industryCode\": \"" + code() + "\", \"industryName\": \"i\", \"amlRiskLevel\": ";
        assertThatThrownBy(() -> FeignRawHttpHelper.post("/industries", start + "\"BANANA\"}")).hasMessageContaining("HTTP 400")
                .hasMessageContaining("LOW, MEDIUM, HIGH");
        final long industry = id(FeignRawHttpHelper.post("/industries", start + "\"high\"}"));
        assertThat(read("/industries/" + industry).get("amlRiskLevel").getAsString()).isEqualTo("HIGH");
        FeignRawHttpHelper.delete("/industries/" + industry);
    }

    @Test
    void aNewSubIndustryCanBeChosenForACustomer() {
        final String name = code();
        final long subIndustry = id(FeignRawHttpHelper.post("/subindustries",
                "{\"subIndustryCode\": \"" + name + "\", \"subIndustryName\": \"" + name + "\", \"industryId\": 1}"));
        final String options = FeignRawHttpHelper.get("/subindustries/options");
        assertThat(options).contains("\"id\":" + subIndustry + ",").contains("\"subIndustryName\":\"" + name + "\"")
                .doesNotContain("riskLevel");
        FeignRawHttpHelper.delete("/subindustries/" + subIndustry);
        assertThat(FeignRawHttpHelper.get("/subindustries/options")).doesNotContain(name);
    }

    @Test
    void anEnhancedCustomerNeedsAnAddressThatIsInUse() {
        final long customerClass = id(FeignRawHttpHelper.post("/customerclasses",
                "{\"classCode\": \"" + code() + "\", \"className\": \"c\", \"legalFormId\": 1, \"kycLevel\": \"ENHANCED\", "
                        + "\"enforceCustPhoto\": false, \"enforceCustSignature\": false, \"enforceCustDocument\": false}"));
        final long client = JsonParser
                .parseString(FeignRawHttpHelper.post("/clients",
                        MicropayClientHelper.withOnboardingDefaults("{\"officeId\": 1, \"legalFormId\": 1, \"firstname\": \"Ann\", "
                                + "\"lastname\": \"" + code() + "\", \"dateOfBirth\": \"1990-01-01\", \"mobileNo\": \"077"
                                + Utils.randomNumberGenerator(7) + "\", \"customerClassId\": " + customerClass
                                + ", \"active\": false, \"submittedOnDate\": \"2024-01-10\", " + DATES + "}")))
                .getAsJsonObject().get("clientId").getAsLong();
        final long type = JsonParser.parseString(FeignRawHttpHelper.get("/client/addresses/template")).getAsJsonObject()
                .getAsJsonArray("addressTypeIdOptions").get(0).getAsJsonObject().get("id").getAsLong();
        final long address = id(FeignRawHttpHelper.post("/client/" + client + "/addresses?type=" + type,
                "{\"addressLine1\": \"Plot 1\", \"city\": \"Kampala\", \"isActive\": false}"));
        FeignRawHttpHelper.post("/clients/" + client + "?command=submit", "{}");
        final String activate = "{\"activationDate\": \"2024-01-11\", " + DATES + "}";
        assertThatThrownBy(() -> FeignRawHttpHelper.post("/clients/" + client + "?command=activate", activate))
                .hasMessageContaining("Enhanced KYC requires at least one active client address.");
        FeignRawHttpHelper.put("/client/" + client + "/addresses", "{\"addressId\": " + address + ", \"isActive\": true}");
        FeignRawHttpHelper.post("/clients/" + client + "?command=activate", activate);
        assertThat(read("/clients/" + client).get("active").getAsBoolean()).isTrue();
    }

    private static JsonObject read(final String path) {
        return JsonParser.parseString(FeignRawHttpHelper.get(path)).getAsJsonObject();
    }

    private static boolean isEmpty(final JsonObject object, final String name) {
        return !object.has(name) || object.get(name).isJsonNull();
    }

    private static long id(final String response) {
        return JsonParser.parseString(response).getAsJsonObject().get("resourceId").getAsLong();
    }

    private static String code() {
        return Utils.uniqueRandomStringGenerator("IT_", 8).toUpperCase();
    }
}
