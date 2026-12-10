/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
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
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.UriInfo;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.engine.exception.FraudEngineException;
import org.apache.fineract.fraud.engine.service.FraudEngineAccess;
import org.apache.fineract.fraud.engine.service.FraudEngineHttpClient;
import org.apache.fineract.fraud.engine.service.FraudEngineHttpClient.EngineResponse;
import org.apache.fineract.fraud.hold.service.FraudHoldConstants;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * The fraud engine's API for the staff app, through Fineract: permissions are checked here, the tenant is always
 * Fineract's current tenant, and the engine's key is added. Not commands: the engine keeps its own alert history.
 * Success bodies are the engine's JSON unchanged (watchlist/refresh aside).
 */
@Path("/v1/fraud/engine")
@Component
@Tag(name = "Micropay Fraud Engine", description = "Alerts, statistics, watchlist screening and rule status from the fraud engine, "
        + "for the current tenant. Errors: 503 error.msg.fraud.engine.unconfigured / .unreachable / .rejected, 404 "
        + "error.msg.fraud.engine.not.found, 400 error.msg.fraud.engine.bad.request, 502 error.msg.fraud.engine.failed.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = FraudHoldConstants.MODULE_ENABLED_PROPERTY, havingValue = "true")
public class FraudEngineApiResource {

    static final Set<String> ALERT_PARAMS = Set.of("type", "status", "severity", "clientId", "assignedTo", "from", "to", "sort", "offset",
            "limit");
    static final Set<String> STATS_PARAMS = Set.of("from", "to");
    static final String ACTOR = "actor";
    static final String TENANT_ID = "tenantId";

    private final PlatformSecurityContext context;
    private final FraudEngineHttpClient engine;

    @GET
    @Path("alerts")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List fraud alerts", operationId = "listFraudEngineAlerts", description = "Query: type, status, severity, "
            + "clientId, assignedTo, from, to, sort, offset, limit (as the engine's /api/v1/alerts); any other parameter is refused. "
            + "Needs READ_FRAUD_HOLD (or ALL_FUNCTIONS_READ).")
    public String listAlerts(@Context final UriInfo uriInfo) {
        FraudEngineAccess.READ_ALERTS.check(context.authenticatedUser());
        return engine.send("GET", "/api/v1/alerts", query(uriInfo, ALERT_PARAMS, true), null);
    }

    @GET
    @Path("alerts/{alertId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "One fraud alert", operationId = "getFraudEngineAlert", description = "With all its reasons and history. 404 "
            + "when the alert belongs to another tenant. Needs READ_FRAUD_HOLD (or ALL_FUNCTIONS_READ), CREATE_FRAUD_HOLD, "
            + "CREATE_CLIENTBLACKLIST, READ_FIAREPORT, CREATE_FIAREPORT, UPDATE_FIAREPORT or MARKSUBMITTED_FIAREPORT.")
    public String getAlert(@PathParam("alertId") final Long alertId) {
        FraudEngineAccess.READ_ALERT.check(context.authenticatedUser());
        return tenantAlert(alertId);
    }

    @PUT
    @Path("alerts/{alertId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Work on a fraud alert", operationId = "updateFraudEngineAlert", description = "Body as the engine's alert "
            + "update: status, verdict, assignedTo, note. actor is set to the signed-in user. 404 when the alert belongs to another "
            + "tenant. Needs READ_FRAUD_HOLD held by a role (ALL_FUNCTIONS_READ is not enough) or MARKSUBMITTED_FIAREPORT.")
    public String updateAlert(@PathParam("alertId") final Long alertId, @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final AppUser user = context.authenticatedUser();
        FraudEngineAccess.UPDATE_ALERT.check(user);
        final JsonObject body = jsonObject(apiRequestBodyAsJson);
        body.addProperty(ACTOR, user.getUsername());
        tenantAlert(alertId);
        return engine.send("PATCH", "/api/v1/alerts/" + alertId, null, body.toString());
    }

    @GET
    @Path("stats")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Fraud alert statistics", operationId = "getFraudEngineStats", description = "Query: from, to (ISO instants). "
            + "Needs READ_FRAUD_HOLD (or ALL_FUNCTIONS_READ).")
    public String stats(@Context final UriInfo uriInfo) {
        FraudEngineAccess.READ_ALERTS.check(context.authenticatedUser());
        return engine.send("GET", "/api/v1/stats", query(uriInfo, STATS_PARAMS, true), null);
    }

    @GET
    @Path("watchlist/sources")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Sanctions lists", operationId = "getFraudEngineWatchlistSources", description = "Each list's version, entry "
            + "count, last load and last error. Needs READ_FRAUD_HOLD (or ALL_FUNCTIONS_READ).")
    public String watchlistSources() {
        FraudEngineAccess.READ_ALERTS.check(context.authenticatedUser());
        return engine.send("GET", "/api/v1/watchlist/sources", null, null);
    }

    @POST
    @Path("watchlist/refresh")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Reload the sanctions lists", operationId = "refreshFraudEngineWatchlist", description = "Returns "
            + "{\"status\":\"started\"}, or {\"status\":\"running\"} when a run is already going. Needs READ_FRAUD_HOLD held by a "
            + "role (ALL_FUNCTIONS_READ is not enough).")
    public String refreshWatchlist() {
        FraudEngineAccess.REFRESH_WATCHLIST.check(context.authenticatedUser());
        final EngineResponse response = engine.exchange("POST", "/api/v1/watchlist/refresh", null, null);
        if (response.status() == 409) {
            return "{\"status\":\"running\"}";
        }
        if (!response.isSuccess()) {
            throw FraudEngineHttpClient.errorFor(response.status());
        }
        return "{\"status\":\"started\"}";
    }

    @POST
    @Path("watchlist/check")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Screen a name", operationId = "checkFraudEngineWatchlist", description = "Body: name, dateOfBirth, partyType "
            + "(PERSON, ENTITY or left out). Nothing is stored. Needs READ_FRAUD_HOLD (or ALL_FUNCTIONS_READ), CREATE_CLIENT, "
            + "CREATE_CLIENTUBO, UPDATE_CLIENTUBO, CREATE_CLIENTBLACKLIST or UPDATE_CLIENTBLACKLIST.")
    public String checkWatchlist(@Parameter(hidden = true) final String apiRequestBodyAsJson) {
        FraudEngineAccess.CHECK_WATCHLIST.check(context.authenticatedUser());
        return engine.send("POST", "/api/v1/watchlist/check", null, jsonObject(apiRequestBodyAsJson).toString());
    }

    @GET
    @Path("rules/status")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Rules in use by the engine", operationId = "getFraudEngineRulesStatus", description = "The rule version the "
            + "engine scores with for this tenant, its source, the next version, last read and error. Needs READ_FRAUDRULESET (or "
            + "ALL_FUNCTIONS_READ).")
    public String rulesStatus() {
        FraudEngineAccess.READ_RULES_STATUS.check(context.authenticatedUser());
        return engine.send("GET", "/api/v1/rules/status", tenantQuery(), null);
    }

    @POST
    @Path("rules/refresh")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Make the engine read the rules now", operationId = "refreshFraudEngineRules", description = "After an "
            + "approval or cancel. Needs READ_FRAUDRULESET, APPROVE_FRAUDRULESET or CANCEL_FRAUDRULESET held by a role.")
    public String refreshRules() {
        FraudEngineAccess.REFRESH_RULES.check(context.authenticatedUser());
        return engine.send("POST", "/api/v1/rules/refresh", tenantQuery(), null);
    }

    /** The alert, or 404 when it is another tenant's. */
    private String tenantAlert(Long alertId) {
        final String body = engine.send("GET", "/api/v1/alerts/" + alertId, null, null);
        final JsonElement alert = FraudEngineHttpClient.parseJson(body);
        if (!alert.isJsonObject() || !belongsToTenant(alert.getAsJsonObject(), tenant())) {
            throw FraudEngineException.notFound();
        }
        return body;
    }

    static boolean belongsToTenant(JsonObject alert, String tenant) {
        final JsonElement tenantId = alert.get(TENANT_ID);
        return tenantId != null && tenantId.isJsonPrimitive() && tenant.equals(tenantId.getAsString());
    }

    /**
     * tenantId (always the current tenant, when asked for) and the allowed query parameters, encoded.
     *
     * @throws UnsupportedParameterException
     *             for any other parameter, tenantId included
     */
    static String query(MultivaluedMap<String, String> parameters, Set<String> allowed, boolean withTenant, String tenant) {
        final List<String> unsupported = new ArrayList<>();
        final StringJoiner query = new StringJoiner("&");
        if (withTenant) {
            query.add(TENANT_ID + "=" + encode(tenant));
        }
        for (Map.Entry<String, List<String>> parameter : parameters.entrySet()) {
            if (!allowed.contains(parameter.getKey())) {
                unsupported.add(parameter.getKey());
                continue;
            }
            for (String value : parameter.getValue()) {
                query.add(parameter.getKey() + "=" + encode(value == null ? "" : value));
            }
        }
        if (!unsupported.isEmpty()) {
            throw new UnsupportedParameterException(unsupported);
        }
        return query.toString();
    }

    private static String query(UriInfo uriInfo, Set<String> allowed, boolean withTenant) {
        return query(uriInfo.getQueryParameters(), allowed, withTenant, tenant());
    }

    private static String tenantQuery() {
        return TENANT_ID + "=" + encode(tenant());
    }

    private static JsonObject jsonObject(String json) {
        try {
            final JsonElement element = json == null || json.isBlank() ? null : JsonParser.parseString(json);
            if (element != null && element.isJsonObject()) {
                return element.getAsJsonObject();
            }
        } catch (JsonParseException e) {
            // refused below
        }
        throw new InvalidJsonException();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    static String tenant() {
        final FineractPlatformTenant tenant = ThreadLocalContextUtil.getTenant();
        return tenant == null ? "default" : tenant.getTenantIdentifier();
    }
}
