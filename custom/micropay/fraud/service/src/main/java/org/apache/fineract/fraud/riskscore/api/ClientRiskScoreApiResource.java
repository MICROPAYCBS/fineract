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
package org.apache.fineract.fraud.riskscore.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.fraud.hold.service.FraudHoldConstants;
import org.apache.fineract.fraud.riskscore.service.RiskScoreConstants;
import org.apache.fineract.fraud.riskscore.service.RiskScoreReadService;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Path("/v1/clients/{clientId}/riskscore")
@Component
@Tag(name = "Micropay Client Risk Score", description = "A customer's automated risk score (0 to 100), the tier it gives (LOW, MEDIUM, "
        + "HIGH; VERY_HIGH on a hard trigger), the factors behind it, overrides approved by a second user, review dates and history.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = FraudHoldConstants.MODULE_ENABLED_PROPERTY, havingValue = "true")
public class ClientRiskScoreApiResource {

    private final PlatformSecurityContext context;
    private final RiskScoreReadService readService;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve a customer's risk score", operationId = "retrieveClientRiskScore", description = "Score, computed and "
            + "effective tier, factors, review dates, overrides and the latest 50 history rows. scored is false until the first calculation.")
    public String retrieve(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId) {
        context.authenticatedUser().validateHasReadPermission(RiskScoreConstants.SCORE_ENTITY);
        return toApiJsonSerializer.serialize(readService.retrieveClient(clientId));
    }

    @POST
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Recalculate or review a customer's risk score", operationId = "actionClientRiskScore", description = "command="
            + "recalculate scores the customer now. command=review records a risk review today (optional body: note) and moves the next "
            + "review date on by the tier's review period.")
    public String action(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @QueryParam("command") @Parameter(description = "recalculate or review") final String commandParam,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final String command = commandParam == null ? "" : commandParam.toLowerCase(Locale.ROOT);
        return toApiJsonSerializer.serialize(commandsSourceWritePlatformService.logCommandSource(switch (command) {
            case "recalculate" -> RiskScoreCommands.recalculate(clientId, apiRequestBodyAsJson);
            case "review" -> RiskScoreCommands.review(clientId, apiRequestBodyAsJson);
            default -> throw new UnrecognizedQueryParamException("command", commandParam, "recalculate", "review");
        }));
    }

    @POST
    @Path("overrides")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Ask for a tier override", operationId = "createClientRiskOverride", description = "Body: tier (LOW, MEDIUM, HIGH, "
            + "VERY_HIGH), reason, optional expiryDate with dateFormat and locale. The override takes effect once a different user approves it.")
    public String requestOverride(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return toApiJsonSerializer.serialize(
                commandsSourceWritePlatformService.logCommandSource(RiskScoreCommands.requestOverride(clientId, apiRequestBodyAsJson)));
    }

    @POST
    @Path("overrides/{overrideId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Approve, reject or remove a tier override", operationId = "actionClientRiskOverride", description = "command="
            + "approve (by a user other than the one who asked; optional note), reject (note required) or remove (ends an override in force "
            + "or withdraws a pending one).")
    public String overrideAction(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @PathParam("overrideId") @Parameter(description = "overrideId") final Long overrideId,
            @QueryParam("command") @Parameter(description = "approve, reject or remove") final String commandParam,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final String action = commandParam == null ? "" : commandParam.toUpperCase(Locale.ROOT);
        if (!RiskScoreCommands.isOverrideAction(action)) {
            throw new UnrecognizedQueryParamException("command", commandParam, "approve", "reject", "remove");
        }
        return toApiJsonSerializer.serialize(commandsSourceWritePlatformService
                .logCommandSource(RiskScoreCommands.decideOverride(action, clientId, overrideId, apiRequestBodyAsJson)));
    }
}
