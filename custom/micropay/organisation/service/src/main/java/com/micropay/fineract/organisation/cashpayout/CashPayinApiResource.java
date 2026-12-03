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
package com.micropay.fineract.organisation.cashpayout;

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
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.springframework.stereotype.Component;

@Path("/v1/cashpayins")
@Component
@Tag(name = "Micropay Cash Pay-ins", description = "Cash received into a cashier's till that is not a customer deposit, such as a "
        + "fee paid in cash or a staff advance repaid. Posted as debit Cash at teller, credit the chosen income, asset or liability "
        + "account, and shown on the till as Cash in. Approval by a second person is the maker-checker setting of CREATE_CASHPAYIN.")
@RequiredArgsConstructor
public class CashPayinApiResource {

    private static final int MAX_LIMIT = 200;

    private final CashPayoutService service;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Cash pay-ins", operationId = "listCashPayins", description = "Newest first, in the user's office and below. "
            + "Users without READ_CASHPAYIN see only the ones they made. Filters: cashierId, tellerId; offset, limit (at most 200).")
    public String list(@QueryParam("cashierId") final Long cashierId, @QueryParam("tellerId") final Long tellerId,
            @QueryParam("offset") final Integer offset, @QueryParam("limit") final Integer limit) {
        return toApiJsonSerializer.serialize(service.list(CashPayoutConstants.DIRECTION_IN, cashierId, tellerId,
                offset == null ? 0 : Math.max(0, offset), limit == null ? 50 : Math.min(MAX_LIMIT, Math.max(1, limit))));
    }

    @GET
    @Path("accounts")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Accounts a pay-in can be posted to", operationId = "listCashPayinAccounts", description = "Enabled income, "
            + "asset and liability detail accounts that take manual entries and are not mapped to a financial activity: id, name, "
            + "glCode, accountType. Needs CREATE_CASHPAYIN or READ_GLACCOUNT.")
    public String accounts() {
        return toApiJsonSerializer.serialize(service.payInAccounts());
    }

    @GET
    @Path("{payinId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "One cash pay-in", operationId = "getCashPayin", description = "With the denominations received.")
    public String one(@PathParam("payinId") final Long payinId) {
        return toApiJsonSerializer.serialize(service.one(CashPayoutConstants.DIRECTION_IN, payinId));
    }

    @POST
    @Path("cashiers/{cashierId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Receive cash into a cashier's till", operationId = "createCashPayin", description = "Needs CREATE_CASHPAYIN "
            + "and follows its maker-checker setting. Body: currencyCode, txnAmount, txnDate, txnNote (the reason), legalTenderLines, "
            + "dateFormat, locale, as for allocate; plus glAccountId (an income, asset or liability detail account), payer and "
            + "reference (optional, such as a receipt number). The pay-in id is in subResourceId.")
    public String create(@PathParam("cashierId") final Long cashierId, @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final CommandWrapper wrapper = new CommandWrapper(null, null, null, null, null, CashPayoutConstants.CREATE,
                CashPayoutConstants.PAYIN_ENTITY, cashierId, null, "/cashpayins/cashiers/" + cashierId,
                StringUtils.isBlank(apiRequestBodyAsJson) ? "{}" : apiRequestBodyAsJson, null, null, null, null, null, null, null, null,
                null);
        return toApiJsonSerializer.serialize(commandsSourceWritePlatformService.logCommandSource(wrapper));
    }
}
