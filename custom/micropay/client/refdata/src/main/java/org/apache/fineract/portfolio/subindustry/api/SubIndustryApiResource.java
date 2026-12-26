/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.subindustry.api;

import com.micropay.fineract.platform.command.MicropayCommandWrapperBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.ToApiJsonSerializer;
import org.apache.fineract.portfolio.industry.service.IndustryReadPlatformService;
import org.apache.fineract.portfolio.refdata.UpdateBody;
import org.apache.fineract.portfolio.subindustry.data.SubIndustryData;
import org.apache.fineract.portfolio.subindustry.data.SubIndustryOptionData;
import org.apache.fineract.portfolio.subindustry.data.SubIndustryRequest;
import org.apache.fineract.portfolio.subindustry.serialization.SubIndustryCommandFromApiJsonDeserializer;
import org.apache.fineract.portfolio.subindustry.service.SubIndustryReadPlatformService;
import org.springframework.stereotype.Component;

@Path("/v1/subindustries")
@Component
@Tag(name = "SubIndustry", description = "Sub-industries used to classify clients. A sub-industry belongs to an industry.")
@RequiredArgsConstructor
public class SubIndustryApiResource {

    private static final String WRITE_OK = "Command accepted. When maker-checker holds the command, the body is "
            + "{ commandId, resourceId, rollbackTransaction: true } and a held create's resourceId does not exist yet.";

    private final SubIndustryReadPlatformService readPlatformService;
    private final IndustryReadPlatformService industryReadPlatformService;
    private final ToApiJsonSerializer<SubIndustryRequest> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List sub-industries", operationId = "retrieveAllSubIndustries", description = "Returns every sub-industry, active and inactive.")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(array = @ArraySchema(schema = @Schema(implementation = SubIndustryData.class))))
    @ApiResponse(responseCode = "403", description = "The user lacks READ_SUBINDUSTRY permission.")
    public List<SubIndustryData> retrieveAll() {
        return this.readPlatformService.retrieveAll();
    }

    @GET
    @Path("/template")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve sub-industry template", operationId = "retrieveSubIndustryTemplate", description = "Returns the allowed status values and the active industries a sub-industry can belong to.")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SubIndustryApiResourceSwagger.GetSubIndustryTemplateResponse.class)))
    public Map<String, Object> retrieveTemplate() {
        final Map<String, Object> response = new HashMap<>();
        response.put("statusOptions", List.of("ACTIVE", "INACTIVE"));
        response.put("industryOptions", this.industryReadPlatformService.retrieveActiveForDropdown());
        return response;
    }

    @GET
    @Path("/options")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List sub-industry options", operationId = "retrieveSubIndustryOptions", description = "Returns the id, code and names of every sub-industry, for the choices on a customer form. Offer only those with active true; the others name what a customer already has. Any signed-in user may read it.")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(array = @ArraySchema(schema = @Schema(implementation = SubIndustryOptionData.class))))
    public List<SubIndustryOptionData> retrieveOptions() {
        return this.readPlatformService.retrieveOptions();
    }

    @GET
    @Path("/{subIndustryId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve sub-industry", operationId = "retrieveSubIndustry", description = "Returns one sub-industry.")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = SubIndustryData.class)))
    @ApiResponse(responseCode = "403", description = "The user lacks READ_SUBINDUSTRY permission.")
    @ApiResponse(responseCode = "404", description = "No sub-industry with this id (error.msg.subindustry.not.found).")
    public SubIndustryData retrieveOne(
            @PathParam("subIndustryId") @Parameter(description = "Sub-industry id", example = "1") final Long subIndustryId) {
        return this.readPlatformService.retrieveOne(subIndustryId);
    }

    @POST
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Create sub-industry", operationId = "createSubIndustry", description = "Creates a sub-industry. subIndustryCode and subIndustryName are required. "
            + "subIndustryCode must be unique. status is ACTIVE or INACTIVE. The command can be held by maker-checker.")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = SubIndustryRequest.class)))
    @ApiResponse(responseCode = "200", description = WRITE_OK, content = @Content(schema = @Schema(implementation = CommandProcessingResult.class)))
    @ApiResponse(responseCode = "400", description = "A field fails validation: subIndustryCode or subIndustryName blank or too long, industryId not positive, status not ACTIVE/INACTIVE.")
    @ApiResponse(responseCode = "403", description = "The user lacks CREATE_SUBINDUSTRY permission, or subIndustryCode already exists (error.msg.subindustry.duplicate.code).")
    @ApiResponse(responseCode = "404", description = "industryId names an industry that does not exist (error.msg.industry.not.found).")
    public CommandProcessingResult create(final SubIndustryRequest request) {
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().createSubIndustry()
                .withJson(this.toApiJsonSerializer.serialize(request)).build();
        return this.commandsSourceWritePlatformService.logCommandSource(commandRequest);
    }

    @PUT
    @Path("/{subIndustryId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Update sub-industry", operationId = "updateSubIndustry", description = "Updates the fields sent. A changed subIndustryCode must stay unique. The command can be held by maker-checker. A null clears an optional value; it is ignored for codes, names, flags and status. ")
    @RequestBody(required = true, content = @Content(schema = @Schema(implementation = SubIndustryRequest.class)))
    @ApiResponse(responseCode = "200", description = WRITE_OK, content = @Content(schema = @Schema(implementation = CommandProcessingResult.class)))
    @ApiResponse(responseCode = "400", description = "A field fails validation.")
    @ApiResponse(responseCode = "403", description = "The user lacks UPDATE_SUBINDUSTRY permission, or subIndustryCode already exists (error.msg.subindustry.duplicate.code).")
    @ApiResponse(responseCode = "404", description = "The sub-industry does not exist (error.msg.subindustry.not.found), or industryId names an industry that does not exist (error.msg.industry.not.found).")
    public CommandProcessingResult update(
            @PathParam("subIndustryId") @Parameter(description = "Sub-industry id", example = "1") final Long subIndustryId,
            @Parameter(hidden = true) final UpdateBody<SubIndustryRequest> body) {
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().updateSubIndustry(subIndustryId)
                .withJson(body.toJson(this.toApiJsonSerializer, SubIndustryCommandFromApiJsonDeserializer.CLEARABLE_PARAMETERS)).build();
        return this.commandsSourceWritePlatformService.logCommandSource(commandRequest);
    }

    @DELETE
    @Path("/{subIndustryId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Delete sub-industry", operationId = "deleteSubIndustry", description = "Deletes a sub-industry that is not in use. The command can be held by maker-checker.")
    @ApiResponse(responseCode = "200", description = WRITE_OK, content = @Content(schema = @Schema(implementation = CommandProcessingResult.class)))
    @ApiResponse(responseCode = "403", description = "The user lacks DELETE_SUBINDUSTRY permission, or the sub-industry is in use (error.msg.subindustry.in.use).")
    @ApiResponse(responseCode = "404", description = "No sub-industry with this id (error.msg.subindustry.not.found).")
    public CommandProcessingResult delete(
            @PathParam("subIndustryId") @Parameter(description = "Sub-industry id", example = "1") final Long subIndustryId) {
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().deleteSubIndustry(subIndustryId).build();
        return this.commandsSourceWritePlatformService.logCommandSource(commandRequest);
    }
}
