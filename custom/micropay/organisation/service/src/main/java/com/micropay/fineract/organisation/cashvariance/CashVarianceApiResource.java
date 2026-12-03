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
package com.micropay.fineract.organisation.cashvariance;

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
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.springframework.stereotype.Component;

@Path("/v1/cashvariances")
@Component
@Tag(name = "Micropay Cash Variances", description = "Close-of-day cash count for a cashier. A count equal to the expected till "
        + "balance settles to the vault at once. A different count is a shortage or an overage: it waits for a supervisor, who "
        + "must be a different user. On approval the counted cash is settled and the difference is posted, a shortage to the "
        + "Cashier shortages account (recoverable from the cashier), an overage to the Cashier overages account.")
@RequiredArgsConstructor
public class CashVarianceApiResource {

    private static final int MAX_LIMIT = 200;
    private static final Map<String, String> DECISIONS = Map.of("approve", CashVarianceConstants.APPROVE, "reject",
            CashVarianceConstants.REJECT, "recover", CashVarianceConstants.RECOVER, "writeoff", CashVarianceConstants.WRITEOFF, "clear",
            CashVarianceConstants.CLEAR);

    private final CashVarianceService service;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Shortages and overages", operationId = "listCashVariances", description = "Newest first, in the user's "
            + "office and below. Users without READ_CASHVARIANCE see only the ones they declared. Filters: status (PENDING, APPROVED, "
            + "REJECTED, CLEARED; comma-separated), type (SHORTAGE, OVERAGE), cashierId, tellerId; offset, limit (at most 200).")
    public String list(@QueryParam("status") final String status, @QueryParam("type") final String type,
            @QueryParam("cashierId") final Long cashierId, @QueryParam("tellerId") final Long tellerId,
            @QueryParam("offset") final Integer offset, @QueryParam("limit") final Integer limit) {
        return toApiJsonSerializer.serialize(service.list(status, type, cashierId, tellerId, offset == null ? 0 : Math.max(0, offset),
                limit == null ? 50 : Math.min(MAX_LIMIT, Math.max(1, limit))));
    }

    @GET
    @Path("{varianceId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "One shortage or overage", operationId = "getCashVariance", description = "With the counted denominations "
            + "and every recovery, write-off or clearance posted against it.")
    public String one(@PathParam("varianceId") final Long varianceId) {
        return toApiJsonSerializer.serialize(service.one(varianceId));
    }

    @POST
    @Path("cashiers/{cashierId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Close a cashier's till with the counted cash", operationId = "closeCashierTill", description = "command=close. "
            + "Needs DECLARE_CASHVARIANCE. Body as for settle: currencyCode, txnAmount (the cash counted), txnDate, txnNote, "
            + "legalTenderLines, dateFormat, locale. When txnAmount equals the till's net cash it is settled and changes.status is "
            + "SETTLED. Otherwise txnNote (the reason) is required, nothing is posted, and changes.status is PENDING with the "
            + "variance in resourceId.")
    public String close(@PathParam("cashierId") final Long cashierId, @QueryParam("command") final String command,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        if (!"close".equalsIgnoreCase(StringUtils.trimToEmpty(command))) {
            throw new UnrecognizedQueryParamException("command", command, "close");
        }
        return toApiJsonSerializer.serialize(log(CashVarianceConstants.DECLARE, cashierId,
                "/cashvariances/cashiers/" + cashierId + "?command=close", apiRequestBodyAsJson));
    }

    @POST
    @Path("{varianceId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Decide or resolve a shortage or overage", operationId = "decideCashVariance", description = "command=approve "
            + "(APPROVE_CASHVARIANCE, body {note?}): not by the user who declared it; refused if the till has moved since the count. "
            + "command=reject (REJECT_CASHVARIANCE, body {reason}). On an approved shortage: command=recover (RECOVER_CASHVARIANCE, "
            + "body {amount, txnDate, note?, glAccountId?}; debits the main vault cash account unless glAccountId is given) and "
            + "command=writeoff (WRITEOFF_CASHVARIANCE, body {amount, txnDate, glAccountId, note}). On an approved overage: "
            + "command=clear (CLEAR_CASHVARIANCE, body {amount, txnDate, glAccountId, note}). Dates take dateFormat and locale.")
    public String decide(@PathParam("varianceId") final Long varianceId, @QueryParam("command") final String command,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final String name = StringUtils.trimToEmpty(command).toLowerCase(Locale.ROOT);
        final String action = DECISIONS.get(name);
        if (action == null) {
            throw new UnrecognizedQueryParamException("command", command, "approve", "reject", "recover", "writeoff", "clear");
        }
        service.requireExists(varianceId);
        return toApiJsonSerializer
                .serialize(log(action, varianceId, "/cashvariances/" + varianceId + "?command=" + name, apiRequestBodyAsJson));
    }

    private CommandProcessingResult log(String action, Long entityId, String href, String json) {
        final CommandWrapper wrapper = new CommandWrapper(null, null, null, null, null, action, CashVarianceConstants.ENTITY, entityId,
                null, href, StringUtils.isBlank(json) ? "{}" : json, null, null, null, null, null, null, null, null, null);
        return commandsSourceWritePlatformService.logCommandSource(wrapper);
    }
}
