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
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.fraud.hold.service.FraudHoldConstants;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.fraud.riskscore.service.RiskScoreConstants;
import org.apache.fineract.fraud.riskscore.service.RiskScoreReadService;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Path("/v1/fraud/riskscore")
@Component
@Tag(name = "Micropay Risk Scoring", description = "The list of scored customers, the scoring settings (versions activated by a second "
        + "user), the country risk list, and the fraud engine's feed: alert counts in, tier changes out.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = FraudHoldConstants.MODULE_ENABLED_PROPERTY, havingValue = "true")
public class RiskScoreApiResource {

    private final PlatformSecurityContext context;
    private final RiskScoreReadService readService;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Path("clients")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List scored customers", operationId = "listRiskScoredClients", description = "tier: comma-separated tiers in "
            + "effect (default all); reviewDue and overridden: true or false; officeId; search (name or account number); orderBy: risk "
            + "(default), review, name or calculated; offset and limit (at most 500). Also returns tierCounts over all scored customers.")
    public String listClients(@QueryParam("tier") final String tier, @QueryParam("reviewDue") final Boolean reviewDue,
            @QueryParam("overridden") final Boolean overridden, @QueryParam("officeId") final Long officeId,
            @QueryParam("search") final String search, @QueryParam("orderBy") final String orderBy,
            @QueryParam("offset") final Integer offset, @QueryParam("limit") final Integer limit) {
        context.authenticatedUser().validateHasReadPermission(RiskScoreConstants.SCORE_ENTITY);
        final List<RiskTier> tiers = new ArrayList<>();
        if (tier != null && !tier.isBlank()) {
            for (String value : tier.split(",")) {
                tiers.add(RiskTier.parse(value)
                        .orElseThrow(() -> new UnrecognizedQueryParamException("tier", value, (Object[]) RiskTier.values())));
            }
        }
        return toApiJsonSerializer.serialize(readService.list(tiers, reviewDue, overridden, officeId, search, orderBy, offset, limit));
    }

    @GET
    @Path("tiers")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Tier changes since a time", operationId = "listRiskTierChanges", description = "For the fraud engine: customers "
            + "whose tier in effect changed after changedSince (ISO date-time, UTC when no offset; default all), oldest first. Page with "
            + "afterClientId (the last row's clientId when the last row's changedOn equals changedSince) and limit (default 500).")
    public String tierChanges(@QueryParam("changedSince") final String changedSince, @QueryParam("afterClientId") final Long afterClientId,
            @QueryParam("limit") final Integer limit) {
        context.authenticatedUser().validateHasReadPermission(RiskScoreConstants.SCORE_ENTITY);
        return toApiJsonSerializer.serialize(readService.tierChanges(since(changedSince), afterClientId, limit));
    }

    @POST
    @Path("signals")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Report a customer's fraud alerts", operationId = "reportClientRiskSignals", description = "For the fraud engine. "
            + "Body: clientId, openAlerts, confirmedAlerts, openWatchlistMatches. Recalculates the score; changes.effectiveTier is the tier in effect.")
    public String reportSignals(@Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return toApiJsonSerializer
                .serialize(commandsSourceWritePlatformService.logCommandSource(RiskScoreCommands.reportSignals(apiRequestBodyAsJson)));
    }

    @GET
    @Path("settings")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List the scoring settings versions", operationId = "listRiskScoreSettings", description = "Newest first; one is ACTIVE.")
    public String settings() {
        context.authenticatedUser().validateHasReadPermission(RiskScoreConstants.SETTINGS_ENTITY);
        return toApiJsonSerializer.serialize(readService.settings());
    }

    @POST
    @Path("settings")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Start a new settings version", operationId = "createRiskScoreSettings", description = "Body: description and "
            + "settings (an object of the keys to change). Starts as a DRAFT copy of the version in force; only one draft at a time.")
    public String createSettings(@Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return toApiJsonSerializer
                .serialize(commandsSourceWritePlatformService.logCommandSource(RiskScoreCommands.createSettings(apiRequestBodyAsJson)));
    }

    @PUT
    @Path("settings/{settingsId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Change a draft settings version", operationId = "updateRiskScoreSettings")
    public String updateSettings(@PathParam("settingsId") final Long settingsId,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return toApiJsonSerializer.serialize(
                commandsSourceWritePlatformService.logCommandSource(RiskScoreCommands.updateSettings(settingsId, apiRequestBodyAsJson)));
    }

    @POST
    @Path("settings/{settingsId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Activate a draft settings version", operationId = "activateRiskScoreSettings", description = "command=activate. "
            + "Must be done by a user other than the one who created or last changed the draft. The version in force is retired.")
    public String activateSettings(@PathParam("settingsId") final Long settingsId, @QueryParam("command") final String commandParam,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        if (!"activate".equalsIgnoreCase(commandParam)) {
            throw new UnrecognizedQueryParamException("command", commandParam, "activate");
        }
        return toApiJsonSerializer.serialize(
                commandsSourceWritePlatformService.logCommandSource(RiskScoreCommands.activateSettings(settingsId, apiRequestBodyAsJson)));
    }

    @DELETE
    @Path("settings/{settingsId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Discard a draft settings version", operationId = "deleteRiskScoreSettings")
    public String deleteSettings(@PathParam("settingsId") final Long settingsId) {
        return toApiJsonSerializer
                .serialize(commandsSourceWritePlatformService.logCommandSource(RiskScoreCommands.deleteSettings(settingsId)));
    }

    @GET
    @Path("countries")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List countries and their risk level", operationId = "listCountryRisk", description = "Every value of the "
            + "COUNTRY code; riskLevel is NONE when the country is not on the list.")
    public String countries() {
        context.authenticatedUser().validateHasReadPermission(RiskScoreConstants.COUNTRY_ENTITY);
        return toApiJsonSerializer.serialize(readService.countries());
    }

    @PUT
    @Path("countries/{countryId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Set a country's risk level", operationId = "updateCountryRisk", description = "Body: riskLevel (NONE, LOW, MEDIUM, "
            + "HIGH), source, listDate with dateFormat and locale, confirmed, notes. NONE takes the country off the list.")
    public String updateCountry(@PathParam("countryId") final Long countryId, @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return toApiJsonSerializer.serialize(
                commandsSourceWritePlatformService.logCommandSource(RiskScoreCommands.updateCountry(countryId, apiRequestBodyAsJson)));
    }

    private static LocalDateTime since(String value) {
        if (value == null || value.isBlank()) {
            return LocalDateTime.of(1970, 1, 1, 0, 0);
        }
        try {
            return OffsetDateTime.parse(value).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        } catch (DateTimeParseException e) {
            try {
                return LocalDateTime.parse(value.endsWith("Z") ? value.substring(0, value.length() - 1) : value);
            } catch (DateTimeParseException e2) {
                throw new PlatformApiDataValidationException("validation.msg.riskscore.changedSince.invalid",
                        "changedSince must be an ISO date-time", "changedSince", e2, value);
            }
        }
    }
}
