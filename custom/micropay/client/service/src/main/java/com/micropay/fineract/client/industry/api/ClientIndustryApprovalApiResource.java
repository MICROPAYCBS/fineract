/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.industry.api;

import com.micropay.fineract.client.industry.data.ClientIndustryStatusData;
import com.micropay.fineract.client.industry.service.ClientIndustryApprovalService;
import com.micropay.fineract.platform.command.MicropayCommandWrapperBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.springframework.stereotype.Component;

@Path("/v1/clients/{clientId}/industry-approvals")
@Component
@Tag(name = "Micropay Prohibited Industry Approvals", description = "Approvals of customers in a prohibited industry. While the "
        + "setting require-prohibited-industry-approval is on, such a customer cannot be active without one.")
@RequiredArgsConstructor
public class ClientIndustryApprovalApiResource {

    private final ClientIndustryApprovalService service;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve a customer's industry approvals", operationId = "retrieveClientIndustryApprovals", description = "Whether approval is required, whether the customer's sub-industry is prohibited and approved, and all approvals, newest first. Needs READ_CLIENT.")
    public ClientIndustryStatusData retrieve(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId) {
        return this.service.retrieve(clientId);
    }

    @POST
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Approve a prohibited sub-industry for a customer", operationId = "approveClientIndustry", description = "Body: subIndustryId and reason (at most 500 characters). The customer is pending or active. For an active customer, approve the new sub-industry first and then change it. The approver may not be the user who created the customer, unless enable-same-maker-checker is on. Needs APPROVE_CLIENTINDUSTRY.")
    public CommandProcessingResult approve(@PathParam("clientId") @Parameter(description = "clientId") final Long clientId,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return this.commandsSourceWritePlatformService.logCommandSource(
                new MicropayCommandWrapperBuilder().approveClientIndustry(clientId).withJson(apiRequestBodyAsJson).build());
    }
}
