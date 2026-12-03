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
package com.micropay.fineract.privacy.api;

import com.micropay.fineract.privacy.PrivacyConstants;
import com.micropay.fineract.privacy.erasure.ClientErasureService;
import com.micropay.fineract.privacy.erasure.ErasureConstants;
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
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Path("/v1/privacy/erasure")
@Component
@Tag(name = "Micropay Privacy Erasure", description = "Erasure of closed customers' personal data after the retention period "
        + "(global configuration privacy-retention-years, default 10). The nightly Privacy Retention job queues customers; one "
        + "user requests the erasure, a different user approves it. The customer is anonymised; accounts, transactions and the "
        + "ledger are kept. Nothing is erased automatically.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = PrivacyConstants.MODULE_ENABLED_PROPERTY, havingValue = "true", matchIfMissing = true)
public class PrivacyErasureApiResource {

    private static final int MAX_LIMIT = 200;

    private final ClientErasureService erasureService;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Path("queue")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "The erasure queue", operationId = "listPrivacyErasures", description = "Needs READ_PRIVACYERASURE. Newest "
            + "first, customers in the user's office and below. Filters: status (QUEUED, REQUESTED, ERASED, REJECTED; comma-separated), "
            + "clientId; offset, limit (at most 200). Queued and requested items carry blocks (fraud alerts as last reported by the "
            + "engine) and legalHold.")
    public String queue(@QueryParam("status") final String status, @QueryParam("clientId") final Long clientId,
            @QueryParam("offset") final Integer offset, @QueryParam("limit") final Integer limit) {
        return toApiJsonSerializer.serialize(erasureService.queue(status, clientId, offset == null ? 0 : Math.max(0, offset),
                limit == null ? 50 : Math.min(MAX_LIMIT, Math.max(1, limit))));
    }

    @GET
    @Path("requests/{erasureId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "One erasure request", operationId = "getPrivacyErasure", description = "Needs READ_PRIVACYERASURE. With "
            + "the evidence once erased: who requested and approved it, when, and what was erased (counts).")
    public String erasure(@PathParam("erasureId") final Long erasureId) {
        return toApiJsonSerializer.serialize(erasureService.erasure(erasureId));
    }

    @GET
    @Path("clients/{clientId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "A customer's erasure status", operationId = "getClientErasureStatus", description = "Needs "
            + "READ_PRIVACYERASURE. Closure and retention dates, legal hold, everything that blocks erasure now (open alerts asked "
            + "of the fraud engine) and the customer's erasure requests.")
    public String clientStatus(@PathParam("clientId") final Long clientId) {
        return toApiJsonSerializer.serialize(erasureService.clientStatus(clientId));
    }

    @POST
    @Path("clients/{clientId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Request erasure of a customer's data", operationId = "requestClientErasure", description = "command=request, "
            + "body {reason}. Needs REQUEST_PRIVACYERASURE. Refused, with the reasons, while anything blocks the erasure (retention "
            + "not ended, open accounts, guarantees, holds, blacklist, FIA reports, open alerts, pending approvals, legal hold).")
    public String request(@PathParam("clientId") final Long clientId, @QueryParam("command") final String command,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        if (!"request".equalsIgnoreCase(StringUtils.trimToEmpty(command))) {
            throw new UnrecognizedQueryParamException("command", command, "request");
        }
        return toApiJsonSerializer.serialize(log(ErasureConstants.REQUEST, ErasureConstants.ENTITY, clientId, clientId,
                "/privacy/erasure/clients/" + clientId + "?command=request", apiRequestBodyAsJson));
    }

    @POST
    @Path("requests/{erasureId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Approve or reject an erasure request", operationId = "decidePrivacyErasure", description = "command=approve "
            + "(APPROVE_PRIVACYERASURE, body {note?}): every block is checked again, then the customer is anonymised. The approver "
            + "must not be the requester. command=reject (REJECT_PRIVACYERASURE, body {reason}).")
    public String decide(@PathParam("erasureId") final Long erasureId, @QueryParam("command") final String command,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final String name = StringUtils.trimToEmpty(command).toLowerCase(Locale.ROOT);
        final String action;
        if ("approve".equals(name)) {
            action = ErasureConstants.APPROVE;
        } else if ("reject".equals(name)) {
            action = ErasureConstants.REJECT;
        } else {
            throw new UnrecognizedQueryParamException("command", command, "approve", "reject");
        }
        final Long clientId = erasureService.clientOf(erasureId);
        final CommandProcessingResult result = log(action, ErasureConstants.ENTITY, clientId, erasureId,
                "/privacy/erasure/requests/" + erasureId + "?command=" + name, apiRequestBodyAsJson);
        if (ErasureConstants.APPROVE.equals(action)) {
            // After the anonymisation is saved: the fraud engine's copy (retried nightly if the engine is down)
            erasureService.scrubInEngine(erasureId);
        }
        return toApiJsonSerializer.serialize(result);
    }

    @POST
    @Path("clients/{clientId}/legalhold")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Place or release a legal hold", operationId = "setClientLegalHold", description = "Body {active, reason}. "
            + "Needs SET_LEGALHOLD. While a legal hold is in force the customer's data cannot be erased.")
    public String legalHold(@PathParam("clientId") final Long clientId, @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return toApiJsonSerializer.serialize(log(ErasureConstants.SET, ErasureConstants.LEGAL_HOLD_ENTITY, clientId, clientId,
                "/privacy/erasure/clients/" + clientId + "/legalhold", apiRequestBodyAsJson));
    }

    private CommandProcessingResult log(String action, String entity, Long clientId, Long entityId, String href, String json) {
        final CommandWrapper wrapper = new CommandWrapper(null, null, clientId, null, null, action, entity, entityId, null, href,
                StringUtils.isBlank(json) ? "{}" : json, null, null, null, null, null, null, null, null, null);
        return commandsSourceWritePlatformService.logCommandSource(wrapper);
    }
}
