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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.micropay.fineract.privacy.PrivacyConstants;
import com.micropay.fineract.privacy.consent.ClientConsentService;
import com.micropay.fineract.privacy.export.ClientPersonalDataExportService;
import com.micropay.fineract.privacy.mask.PrivacyItem;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import com.micropay.fineract.privacy.service.PrivacyRequestInfo;
import com.micropay.fineract.privacy.service.PrivacyRevealService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Path("/v1/privacy")
@Component
@Tag(name = "Micropay Privacy", description = "Clients' personal data is masked for users without READ_CLIENTPII. A user with "
        + "REVEAL_CLIENTPII can show one client's data for a while, giving a reason. Every view of a client's data is logged.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = PrivacyConstants.MODULE_ENABLED_PROPERTY, havingValue = "true", matchIfMissing = true)
public class PrivacyApiResource {

    private static final int MAX_LIMIT = 500;

    private final PlatformSecurityContext context;
    private final PrivacyRevealService revealService;
    private final PrivacyAccessService accessService;
    private final PrivacyAccessLogService accessLogService;
    private final ClientConsentService consentService;
    private final ClientPersonalDataExportService exportService;
    private final FromJsonHelper fromJsonHelper;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Path("clients/{clientId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "What the user may see of a client's personal data", operationId = "getClientPrivacy", description = "piiVisible: "
            + "the data is shown in full (seesAll: READ_CLIENTPII; or a reveal until revealedUntil). canReveal: REVEAL_CLIENTPII.")
    public String status(@PathParam("clientId") final Long clientId) {
        return toApiJsonSerializer.serialize(revealService.status(clientId));
    }

    @POST
    @Path("clients/{clientId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Show a client's personal data for a while", operationId = "revealClientPii", description = "command=reveal, "
            + "body {reason}. Needs REVEAL_CLIENTPII. Shows the client's data in full to this user for the configured minutes; logged.")
    public String act(@PathParam("clientId") final Long clientId, @QueryParam("command") final String command,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        if (!"reveal".equalsIgnoreCase(StringUtils.trimToEmpty(command))) {
            throw new UnrecognizedQueryParamException("command", command, "reveal");
        }
        final CommandWrapper wrapper = new CommandWrapper(null, null, clientId, null, null, PrivacyConstants.REVEAL_ACTION,
                PrivacyConstants.CLIENTPII_ENTITY, clientId, null, "/privacy/clients/" + clientId + "?command=reveal",
                StringUtils.isBlank(apiRequestBodyAsJson) ? "{}" : apiRequestBodyAsJson, null, null, null, null, null, null, null, null,
                null);
        return toApiJsonSerializer.serialize(commandsSourceWritePlatformService.logCommandSource(wrapper));
    }

    @GET
    @Path("consents/template")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Consent purposes and channels", operationId = "getClientConsentTemplate", description = "Needs READ_, CREATE_ or "
            + "WITHDRAW_CLIENTCONSENT. The active values of the ConsentPurpose and ConsentChannel codes: {id, key, name}; a purpose that is recorded for "
            + "information only (core processing, whose lawful basis is the contract) has informationOnly true.")
    public String consentTemplate() {
        return toApiJsonSerializer.serialize(consentService.template());
    }

    @GET
    @Path("clients/{clientId}/consents")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "A client's consent", operationId = "listClientConsents", description = "Needs READ_CLIENTCONSENT. current: "
            + "the consent in force per purpose (status GIVEN, WITHDRAWN or NOT_RECORDED, which counts as not given); history: every "
            + "change, newest first. Logged in the privacy access log (CONSENTS).")
    public String consents(@PathParam("clientId") final Long clientId, @HeaderParam("X-Forwarded-For") final String forwardedFor) {
        return toApiJsonSerializer.serialize(consentService.consents(clientId, forwardedFor));
    }

    @POST
    @Path("clients/{clientId}/consents")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Record that a client gave or withdrew consent", operationId = "recordClientConsent", description = "Body "
            + "{purposeId, channelId, consentDate, dateFormat, locale, evidenceDocumentId?, notes?}. Without command, or command=give: "
            + "consent given (CREATE_CLIENTCONSENT). command=withdraw: consent withdrawn, effective at once (WITHDRAW_CLIENTCONSENT). "
            + "A new record each time; earlier records are kept. Can be put under maker-checker.")
    public String recordConsent(@PathParam("clientId") final Long clientId, @QueryParam("command") final String command,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final String name = StringUtils.trimToEmpty(command).toLowerCase(Locale.ROOT);
        final String action;
        if (name.isEmpty() || "give".equals(name)) {
            action = "CREATE";
        } else if ("withdraw".equals(name)) {
            action = "WITHDRAW";
        } else {
            throw new UnrecognizedQueryParamException("command", command, "give", "withdraw");
        }
        final String href = "/privacy/clients/" + clientId + "/consents" + (name.isEmpty() ? "" : "?command=" + name);
        final CommandWrapper wrapper = new CommandWrapper(null, null, clientId, null, null, action, PrivacyConstants.CONSENT_ENTITY,
                clientId, null, href, StringUtils.isBlank(apiRequestBodyAsJson) ? "{}" : apiRequestBodyAsJson, null, null, null, null, null,
                null, null, null, null);
        return toApiJsonSerializer.serialize(commandsSourceWritePlatformService.logCommandSource(wrapper));
    }

    @POST
    @Path("clients/{clientId}/export")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Export a client's personal data", operationId = "exportClientPersonalData", description = "For a data "
            + "subject access request. Body {reason}. Needs EXPORT_CLIENTPERSONALDATA and the client in the user's office or below. "
            + "Logged as a command (audit) and in the privacy access log (EXPORT). Returns the client's data unmasked: profile, "
            + "identifiers, addresses, contacts, family, income sources, compliance profile, other bank accounts, beneficial owners, "
            + "client data tables, consents, accounts with balances and the last 12 months of transactions, notes and the list of "
            + "documents (not the files). Investigation data (FIA reports, alerts, watchlist matches, blacklist, risk scores, holds "
            + "and block reasons) is left out.")
    public String exportPersonalData(@PathParam("clientId") final Long clientId,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final AppUser user = context.authenticatedUser();
        exportService.requireCanExport(user, clientId);
        final CommandWrapper wrapper = new CommandWrapper(null, null, clientId, null, null, ClientPersonalDataExportService.ACTION,
                ClientPersonalDataExportService.ENTITY, clientId, null, "/privacy/clients/" + clientId + "/export",
                StringUtils.isBlank(apiRequestBodyAsJson) ? "{}" : apiRequestBodyAsJson, null, null, null, null, null, null, null, null,
                null);
        commandsSourceWritePlatformService.logCommandSource(wrapper);
        return toApiJsonSerializer.serialize(exportService.export(clientId, user));
    }

    @GET
    @Path("accesslog")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Who viewed which client's data", operationId = "listPrivacyAccessLog", description = "Needs "
            + "READ_PRIVACYACCESSLOG. Newest first. Filters: clientId, userId, item (PROFILE, CONTACTS, ADDRESSES, FAMILY, "
            + "IDENTIFIERS, COMPLIANCE_PROFILE, DOCUMENTS, PHOTO, DATATABLE, PII_REPORT, EXPORT, REVEAL, CONSENTS, ERASURE), fromDate and toDate "
            + "(yyyy-MM-dd, UTC, inclusive); offset, limit (at most 500).")
    public String accessLog(@QueryParam("clientId") final Long clientId, @QueryParam("userId") final Long userId,
            @QueryParam("item") final String item, @QueryParam("fromDate") final String fromDate, @QueryParam("toDate") final String toDate,
            @QueryParam("offset") final Integer offset, @QueryParam("limit") final Integer limit) {
        context.authenticatedUser().validateHasReadPermission(PrivacyConstants.ACCESS_LOG_ENTITY);
        final String itemName = StringUtils.isBlank(item) ? null : item.trim().toUpperCase(Locale.ROOT);
        if (itemName != null && Arrays.stream(PrivacyItem.values()).noneMatch(i -> i.name().equals(itemName))) {
            throw new UnrecognizedQueryParamException("item", item, (Object[]) PrivacyItem.values());
        }
        final PrivacyAccessLogService.Filter filter = new PrivacyAccessLogService.Filter(clientId, userId, itemName,
                date("fromDate", fromDate), date("toDate", toDate), offset == null ? 0 : Math.max(0, offset),
                limit == null ? 50 : Math.min(MAX_LIMIT, Math.max(1, limit)));
        return toApiJsonSerializer.serialize(accessLogService.list(filter));
    }

    @POST
    @Path("accesslog/exports")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Log an export of client data", operationId = "logPrivacyExport", description = "For the staff app: records "
            + "that the user exported client data (body: what, e.g. \"Clients CSV\"; clientId when it is one client's; rows). Always logged.")
    public String logExport(@Parameter(hidden = true) final String apiRequestBodyAsJson,
            @HeaderParam("X-Forwarded-For") final String forwardedFor) {
        final AppUser user = context.authenticatedUser();
        final JsonElement body = fromJsonHelper.parse(StringUtils.isBlank(apiRequestBodyAsJson) ? "{}" : apiRequestBodyAsJson);
        final JsonObject object = body != null && body.isJsonObject() ? body.getAsJsonObject() : new JsonObject();
        final String what = StringUtils.trimToNull(fromJsonHelper.extractStringNamed("what", object));
        if (what == null) {
            throw new PlatformApiDataValidationException("validation.msg.privacy.export.what.cannot.be.blank",
                    "The parameter `what` is mandatory.", "what");
        }
        final Long clientId = fromJsonHelper.extractLongNamed("clientId", object);
        final Long rows = fromJsonHelper.extractLongNamed("rows", object);
        final String detail = rows == null ? what : what + " (" + rows + (rows == 1 ? " row)" : " rows)");
        accessLogService.record(user.getId(), clientId, PrivacyItem.EXPORT, detail, !accessService.seesAllPersonalData(user),
                PrivacyRequestInfo.ipAddress(forwardedFor), PrivacyRequestInfo.correlationId());
        return toApiJsonSerializer.serialize(Map.of("logged", true));
    }

    private static LocalDate date(String name, String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new PlatformApiDataValidationException("validation.msg.privacy.accesslog." + name + ".invalid",
                    "`" + name + "` must be a date (yyyy-MM-dd).", name, e, value);
        }
    }
}
