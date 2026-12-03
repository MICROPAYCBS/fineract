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
package org.apache.fineract.fraud.blacklist.api;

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
import org.apache.fineract.fraud.blacklist.service.BlacklistConstants;
import org.apache.fineract.fraud.blacklist.service.BlacklistReadService;
import org.apache.fineract.fraud.hold.service.FraudHoldConstants;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Path("/v1/clients/{clientId}/blacklist")
@Component
@Tag(name = "Micropay Client Blacklist", description = "Blacklist entries of one customer. An entry in force (not removed, started "
        + "and not ended) can refuse new savings, share and loan applications and block money in or out of the customer's active "
        + "savings accounts. Digital channel and card issuance blocks are recorded for the systems that enforce them.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = FraudHoldConstants.MODULE_ENABLED_PROPERTY, havingValue = "true")
public class ClientBlacklistApiResource {

    private static final String REMOVE_COMMAND = "remove";

    private final PlatformSecurityContext context;
    private final BlacklistReadService readService;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List a customer's blacklist entries", operationId = "retrieveClientBlacklistEntries", description = "Newest "
            + "first, removed ones included.")
    public String retrieveEntries(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId) {
        context.authenticatedUser().validateHasReadPermission(BlacklistConstants.ENTITY_NAME);
        return toApiJsonSerializer.serialize(readService.retrieveClientEntries(clientId));
    }

    @GET
    @Path("{entryId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve a blacklist entry", operationId = "retrieveClientBlacklistEntry")
    public String retrieveEntry(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @PathParam("entryId") @Parameter(description = "entryId") final Long entryId) {
        context.authenticatedUser().validateHasReadPermission(BlacklistConstants.ENTITY_NAME);
        return toApiJsonSerializer.serialize(readService.retrieveEntry(clientId, entryId));
    }

    @POST
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Blacklist a customer", operationId = "createClientBlacklistEntry", description = "Body: reasonId (a value "
            + "of the BlacklistReason code), optional categoryId, riskId, sourceType (MANUAL, WATCHLIST, FRAUD_ALERT, CREDIT_BUREAU, "
            + "REGULATOR), reference, startDate (default today), endDate, reviewDate, comments, dateFormat and locale, and the booleans "
            + "blockAccountOpening, blockLoanApplication, blockDeposits, blockWithdrawals, blockTransfers, blockDigitalChannels, "
            + "blockCardIssuance, sanctionsMatch, pep, fraud and creditBureau.")
    public String createEntry(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().createClientBlacklistEntry(clientId)
                .withJson(apiRequestBodyAsJson).build();
        final CommandProcessingResult result = commandsSourceWritePlatformService.logCommandSource(commandRequest);
        return toApiJsonSerializer.serialize(result);
    }

    @PUT
    @Path("{entryId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Change a blacklist entry", operationId = "updateClientBlacklistEntry", description = "Same fields as the "
            + "create; only the fields sent change. Moving the review date past today records a review and makes a PENDING_REVIEW "
            + "entry ACTIVE again.")
    public String updateEntry(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @PathParam("entryId") @Parameter(description = "entryId") final Long entryId,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().updateClientBlacklistEntry(clientId, entryId)
                .withJson(apiRequestBodyAsJson).build();
        final CommandProcessingResult result = commandsSourceWritePlatformService.logCommandSource(commandRequest);
        return toApiJsonSerializer.serialize(result);
    }

    @POST
    @Path("{entryId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Remove a blacklist entry", operationId = "removeClientBlacklistEntry", description = "Use command=remove. "
            + "Optional body: note. Lifts the account blocks the entry made.")
    public String removeEntry(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @PathParam("entryId") @Parameter(description = "entryId") final Long entryId,
            @QueryParam("command") @Parameter(description = "remove") final String commandParam,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        if (!REMOVE_COMMAND.equalsIgnoreCase(commandParam)) {
            throw new UnrecognizedQueryParamException("command", commandParam, REMOVE_COMMAND);
        }
        final String json = apiRequestBodyAsJson == null || apiRequestBodyAsJson.isBlank() ? "{}" : apiRequestBodyAsJson;
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().removeClientBlacklistEntry(clientId, entryId)
                .withJson(json).build();
        final CommandProcessingResult result = commandsSourceWritePlatformService.logCommandSource(commandRequest);
        return toApiJsonSerializer.serialize(result);
    }
}
