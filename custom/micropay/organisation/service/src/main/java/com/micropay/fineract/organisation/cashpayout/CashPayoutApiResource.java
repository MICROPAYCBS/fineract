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

@Path("/v1/cashpayouts")
@Component
@Tag(name = "Micropay Cash Payouts", description = "Cash paid out of a cashier's till for an expense, such as a transport refund. "
        + "Posted as debit the expense account, credit Cash at teller, and shown on the till as Cash out. Approval by a second "
        + "person is the maker-checker setting of CREATE_CASHPAYOUT.")
@RequiredArgsConstructor
public class CashPayoutApiResource {

    private static final int MAX_LIMIT = 200;

    private final CashPayoutService service;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Cash payouts", operationId = "listCashPayouts", description = "Newest first, in the user's office and below. "
            + "Users without READ_CASHPAYOUT see only the ones they made. Filters: cashierId, tellerId; offset, limit (at most 200).")
    public String list(@QueryParam("cashierId") final Long cashierId, @QueryParam("tellerId") final Long tellerId,
            @QueryParam("offset") final Integer offset, @QueryParam("limit") final Integer limit) {
        return toApiJsonSerializer.serialize(service.list(cashierId, tellerId, offset == null ? 0 : Math.max(0, offset),
                limit == null ? 50 : Math.min(MAX_LIMIT, Math.max(1, limit))));
    }

    @GET
    @Path("accounts")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Accounts a payout can be posted to", operationId = "listCashPayoutAccounts", description = "Enabled "
            + "expense detail accounts that take manual entries and are not mapped to a financial activity: id, name, glCode. "
            + "Needs CREATE_CASHPAYOUT or READ_GLACCOUNT.")
    public String accounts() {
        return toApiJsonSerializer.serialize(service.expenseAccounts());
    }

    @GET
    @Path("{payoutId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "One cash payout", operationId = "getCashPayout", description = "With the denominations paid out.")
    public String one(@PathParam("payoutId") final Long payoutId) {
        return toApiJsonSerializer.serialize(service.one(payoutId));
    }

    @POST
    @Path("cashiers/{cashierId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Pay cash out of a cashier's till", operationId = "createCashPayout", description = "Needs CREATE_CASHPAYOUT "
            + "and follows its maker-checker setting. Body: currencyCode, txnAmount, txnDate, txnNote (the reason), legalTenderLines, "
            + "dateFormat, locale, as for settle; plus glAccountId (an enabled expense detail account), payee and reference "
            + "(optional, such as a receipt number). Refused when the till holds less than txnAmount. The payout id is in "
            + "subResourceId.")
    public String create(@PathParam("cashierId") final Long cashierId, @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final CommandWrapper wrapper = new CommandWrapper(null, null, null, null, null, CashPayoutConstants.CREATE,
                CashPayoutConstants.ENTITY, cashierId, null, "/cashpayouts/cashiers/" + cashierId,
                StringUtils.isBlank(apiRequestBodyAsJson) ? "{}" : apiRequestBodyAsJson, null, null, null, null, null, null, null, null,
                null);
        return toApiJsonSerializer.serialize(commandsSourceWritePlatformService.logCommandSource(wrapper));
    }
}
