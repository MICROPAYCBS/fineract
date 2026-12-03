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
package org.apache.fineract.fraud.ubo.api;

import com.micropay.fineract.platform.command.MicropayCommandWrapperBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.fraud.hold.service.FraudHoldConstants;
import org.apache.fineract.fraud.ubo.service.UboConstants;
import org.apache.fineract.fraud.ubo.service.UboReadService;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Path("/v1/clients/{clientId}/ubos")
@Component
@Tag(name = "Micropay Beneficial Owners", description = "Ultimate beneficial owners of organisation customers. The active owners "
        + "together may hold at most 100%. The response says whether an owner at or above the significant-ownership threshold "
        + "is listed.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = FraudHoldConstants.MODULE_ENABLED_PROPERTY, havingValue = "true")
public class ClientUboApiResource {

    private static final String DEACTIVATE_COMMAND = "deactivate";

    private final PlatformSecurityContext context;
    private final UboReadService readService;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List a customer's beneficial owners", operationId = "retrieveClientUbos")
    public String retrieve(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId) {
        context.authenticatedUser().validateHasReadPermission(UboConstants.ENTITY_NAME);
        return toApiJsonSerializer.serialize(readService.retrieve(clientId));
    }

    @POST
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Add a beneficial owner", operationId = "createClientUbo", description = "Body: uboName, ownershipPercentage, "
            + "optional identificationTypeId (Customer Identifier code), identificationNumber, nationalityCountryId (COUNTRY code), "
            + "pep and locale.")
    public String create(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().createClientUbo(clientId).withJson(apiRequestBodyAsJson)
                .build();
        final CommandProcessingResult result = commandsSourceWritePlatformService.logCommandSource(commandRequest);
        return toApiJsonSerializer.serialize(result);
    }

    @PUT
    @Path("{uboId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Change a beneficial owner", operationId = "updateClientUbo", description = "Only the fields sent change.")
    public String update(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @PathParam("uboId") @Parameter(description = "uboId") final Long uboId,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().updateClientUbo(clientId, uboId)
                .withJson(apiRequestBodyAsJson).build();
        final CommandProcessingResult result = commandsSourceWritePlatformService.logCommandSource(commandRequest);
        return toApiJsonSerializer.serialize(result);
    }

    @POST
    @Path("{uboId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Deactivate a beneficial owner", operationId = "deactivateClientUbo", description = "Use command=deactivate.")
    public String deactivate(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @PathParam("uboId") @Parameter(description = "uboId") final Long uboId,
            @QueryParam("command") @Parameter(description = "deactivate") final String commandParam,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        if (!DEACTIVATE_COMMAND.equalsIgnoreCase(commandParam)) {
            throw new UnrecognizedQueryParamException("command", commandParam, DEACTIVATE_COMMAND);
        }
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().deactivateClientUbo(clientId, uboId).withJson("{}")
                .build();
        final CommandProcessingResult result = commandsSourceWritePlatformService.logCommandSource(commandRequest);
        return toApiJsonSerializer.serialize(result);
    }
}
