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
package org.apache.fineract.fraud.ruleset.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.fraud.hold.service.FraudHoldConstants;
import org.apache.fineract.fraud.ruleset.service.FraudRuleSetConstants;
import org.apache.fineract.fraud.ruleset.service.FraudRuleSetReadService;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Path("/v1/fraud/rulesets")
@Component
@Tag(name = "Micropay Fraud Rules", description = "Versions of the fraud engine's rules and the large cash report settings: drafted, "
        + "sent for approval, approved by a second user effective at once or from a later time. The fraud engine reads the version in "
        + "force from /effective.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = FraudHoldConstants.MODULE_ENABLED_PROPERTY, havingValue = "true")
public class FraudRuleSetApiResource {

    private static final Set<String> COMMANDS = Set.of("submit", "approve", "reject", "cancel");

    private final PlatformSecurityContext context;
    private final FraudRuleSetReadService readService;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List the fraud rule versions", operationId = "listFraudRuleSets", description = "Newest first, with their "
            + "settings. status: DRAFT, PENDING, SCHEDULED, ACTIVE (the one in force), RETIRED or CANCELLED.")
    public String list() {
        context.authenticatedUser().validateHasReadPermission(FraudRuleSetConstants.ENTITY);
        return toApiJsonSerializer.serialize(readService.list());
    }

    @GET
    @Path("effective")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "The fraud rules in force", operationId = "getEffectiveFraudRuleSets", description = "For the fraud engine: "
            + "current (the version in force), next (the next scheduled version, or null) and serverTime.")
    public String effective() {
        context.authenticatedUser().validateHasReadPermission(FraudRuleSetConstants.ENTITY);
        return toApiJsonSerializer.serialize(readService.effective());
    }

    @GET
    @Path("{ruleSetId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "One fraud rule version", operationId = "getFraudRuleSet")
    public String get(@PathParam("ruleSetId") final Long ruleSetId) {
        context.authenticatedUser().validateHasReadPermission(FraudRuleSetConstants.ENTITY);
        return toApiJsonSerializer.serialize(readService.get(ruleSetId));
    }

    @POST
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Start a new version", operationId = "createFraudRuleSet", description = "Body: description and settings (the "
            + "settings to change, nested as in the version; null removes a currency or list entry). Starts as a DRAFT copy of the "
            + "version in force; one version can be in preparation or waiting for approval at a time.")
    public String create(@Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return submit(wrap(FraudRuleSetConstants.ACTION_CREATE, null, "/fraud/rulesets", apiRequestBodyAsJson));
    }

    @PUT
    @Path("{ruleSetId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Change a draft version", operationId = "updateFraudRuleSet", description = "Body as for create.")
    public String update(@PathParam("ruleSetId") final Long ruleSetId, @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return submit(wrap(FraudRuleSetConstants.ACTION_UPDATE, ruleSetId, "/fraud/rulesets/" + ruleSetId, apiRequestBodyAsJson));
    }

    @POST
    @Path("{ruleSetId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Send, approve, reject or cancel a version", operationId = "actOnFraudRuleSet", description = "command=submit "
            + "(a draft, for approval); approve (body: effectiveFrom, an ISO date-time with offset; now when left out; by a user other "
            + "than the one who made, last changed or sent it); reject (body: reason; back to a draft); cancel (a version approved for "
            + "a later time, before that time).")
    public String act(@PathParam("ruleSetId") final Long ruleSetId, @QueryParam("command") final String commandParam,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final String command = commandParam == null ? "" : commandParam.toLowerCase(Locale.ROOT);
        if (!COMMANDS.contains(command)) {
            throw new UnrecognizedQueryParamException("command", commandParam, COMMANDS.toArray());
        }
        return submit(wrap(command.toUpperCase(Locale.ROOT), ruleSetId, "/fraud/rulesets/" + ruleSetId + "?command=" + command,
                apiRequestBodyAsJson));
    }

    @DELETE
    @Path("{ruleSetId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Discard a draft version", operationId = "deleteFraudRuleSet")
    public String delete(@PathParam("ruleSetId") final Long ruleSetId) {
        return submit(wrap(FraudRuleSetConstants.ACTION_DELETE, ruleSetId, "/fraud/rulesets/" + ruleSetId, "{}"));
    }

    private String submit(CommandWrapper wrapper) {
        return toApiJsonSerializer.serialize(commandsSourceWritePlatformService.logCommandSource(wrapper));
    }

    /** Built here so the module needs no change to the shared command builder. */
    static CommandWrapper wrap(String action, Long id, String href, String json) {
        return new CommandWrapper(null, null, null, null, null, action, FraudRuleSetConstants.ENTITY, id, null, href,
                json == null || json.isBlank() ? "{}" : json, null, null, null, null, null, null, null, null, null);
    }
}
