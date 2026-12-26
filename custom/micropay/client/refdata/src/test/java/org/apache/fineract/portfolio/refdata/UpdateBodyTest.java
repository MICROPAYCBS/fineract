/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.refdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.serialization.CommandProcessingResultJsonSerializer;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.serialization.ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.infrastructure.core.serialization.ToApiJsonSerializer;
import org.apache.fineract.portfolio.customerclass.api.CustomerClassApiResource;
import org.apache.fineract.portfolio.industry.api.IndustryApiResource;
import org.apache.fineract.portfolio.sector.api.SectorApiResource;
import org.apache.fineract.portfolio.subindustry.api.SubIndustryApiResource;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** What the update endpoints hand on, read as the server reads a body: from the type of the endpoint's parameter. */
class UpdateBodyTest {

    private final ObjectMapper mapper = new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);

    @Test
    void anOptionalValueSentAsNullIsHandedOnAsNull() throws Exception {
        assertThat(update(new SectorApiResource(null, serializer(), this.commands),
                "{'sectorName':'n','description':null,'parentId':null,'riskLevel':null,'regulatoryCode':null}"))
                .contains("'sectorName':'n'", "'description':null", "'parentId':null", "'riskLevel':null", "'regulatoryCode':null");
        for (Object resource : List.of(new IndustryApiResource(null, null, serializer(), this.commands),
                new SubIndustryApiResource(null, null, serializer(), this.commands))) {
            final String parent = resource instanceof IndustryApiResource ? "sectorId" : "industryId";
            assertThat(update(resource,
                    "{'description':null,'" + parent + "':null,'regulatoryCode':null,'riskLevel':null,'amlRiskLevel':null,"
                            + "'creditRiskLevel':null,'exposureLimit':null,'expectedTurnoverMin':null,'expectedTurnoverMax':null}"))
                    .contains("'" + parent + "':null", "'exposureLimit':null", "'expectedTurnoverMin':null", "'expectedTurnoverMax':null",
                            "'amlRiskLevel':null", "'creditRiskLevel':null");
        }
        assertThat(update(new CustomerClassApiResource(null, serializer(), this.commands),
                "{'legalFormId':2,'minAge':null,'maxAge':null,'restrictionId':null,'customerType':null,'riskLevel':null,'kycLevel':null}"))
                .contains("'legalFormId':2", "'minAge':null", "'maxAge':null", "'restrictionId':null", "'customerType':null",
                        "'riskLevel':null", "'kycLevel':null");
    }

    @Test
    void aNullForAValueThatIsNeverEmptyIsStillIgnored() throws Exception {
        assertThat(update(new SectorApiResource(null, serializer(), this.commands),
                "{'sectorCode':null,'sectorName':null,'status':null,'unknown':null}")).isEqualTo("{}");
        assertThat(update(new IndustryApiResource(null, null, serializer(), this.commands),
                "{'industryCode':null,'prohibitedIndustry':null,'requiresEdd':null,'riskLevel':null}")).isEqualTo("{'riskLevel':null}");
        assertThat(update(new CustomerClassApiResource(null, serializer(), this.commands),
                "{'legalFormId':null,'loanEligible':null,'enhancedDueDiligence':null,'minAge':18}")).isEqualTo("{'minAge':18}");
    }

    @Test
    void whatIsLeftOutStaysOutAndABadBodyIsRefused() throws Exception {
        final SectorApiResource sectors = new SectorApiResource(null, serializer(), this.commands);
        assertThat(update(sectors, "{'riskLevel':'LOW'}")).isEqualTo("{'riskLevel':'LOW'}");
        assertThat(update(sectors, "null")).as("no body").isNull();
        for (String bad : List.of("", "{'parentId':'abc'}", "{'parentId':", "[1]", "'text'")) {
            assertThrows(JsonProcessingException.class, () -> update(sectors, bad), bad);
        }
    }

    private String update(final Object resource, final String body) throws Exception {
        final Method update = Arrays.stream(resource.getClass().getMethods()).filter(method -> "update".equals(method.getName()))
                .findFirst().orElseThrow();
        final Object request = this.mapper.readValue(body.replace('\'', '"'),
                this.mapper.getTypeFactory().constructType(update.getGenericParameterTypes()[1]));
        clearInvocations(this.commands);
        update.invoke(resource, 5L, request);
        final ArgumentCaptor<CommandWrapper> command = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(this.commands).logCommandSource(command.capture());
        final String json = command.getValue().getJson();
        return json == null ? null : json.replace('"', '\'');
    }

    private static <T> ToApiJsonSerializer<T> serializer() {
        return new DefaultToApiJsonSerializer<>(new ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson(),
                new CommandProcessingResultJsonSerializer(), new GoogleGsonSerializerHelper());
    }
}
