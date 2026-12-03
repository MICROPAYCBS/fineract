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
package org.apache.fineract.fraud.fia.api;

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
import jakarta.ws.rs.core.Response;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.fraud.fia.data.FiaReportStatus;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.service.FiaConstants;
import org.apache.fineract.fraud.fia.service.FiaReportReadService;
import org.apache.fineract.fraud.fia.service.FiaReportRepository;
import org.apache.fineract.fraud.hold.service.FraudHoldConstants;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Path("/v1/fia/reports")
@Component
@Tag(name = "Micropay FIA Reports", description = "Reports to the Financial Intelligence Authority. A suspicious transaction report "
        + "(STR) is prepared, sent for approval, approved or rejected by a user who did not prepare it, downloaded as goAML XML and "
        + "marked submitted with FIA's reference. Approved and submitted reports cannot change.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = FraudHoldConstants.MODULE_ENABLED_PROPERTY, havingValue = "true")
public class FiaReportApiResource {

    private static final int MAX_LIMIT = 200;

    private final PlatformSecurityContext context;
    private final FiaReportReadService readService;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List FIA reports", operationId = "listFiaReports", description = "type: STR or LCTR; status: comma-separated "
            + "statuses; overdue: true or false; clientId; search (reference, customer, account number or FIA reference); orderBy: created "
            + "(default), due or reference; offset and limit (at most 200). Also returns statusCounts and overdueCount, which ignore the "
            + "status and overdue filters.")
    public String list(@QueryParam("type") final String type, @QueryParam("status") final String status,
            @QueryParam("overdue") final Boolean overdue, @QueryParam("clientId") final Long clientId,
            @QueryParam("search") final String search, @QueryParam("orderBy") final String orderBy,
            @QueryParam("offset") final Integer offset, @QueryParam("limit") final Integer limit) {
        context.authenticatedUser().validateHasReadPermission(FiaConstants.ENTITY);
        final FiaReportType reportType = type == null || type.isBlank() ? null
                : FiaReportType.parse(type).orElseThrow(() -> new UnrecognizedQueryParamException("type", type, "STR", "LCTR"));
        final List<FiaReportStatus> statuses = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            for (String value : status.split(",")) {
                statuses.add(FiaReportStatus.parse(value)
                        .orElseThrow(() -> new UnrecognizedQueryParamException("status", value, (Object[]) FiaReportStatus.values())));
            }
        }
        final int pageLimit = limit == null || limit <= 0 ? 50 : Math.min(limit, MAX_LIMIT);
        return toApiJsonSerializer.serialize(readService.list(new FiaReportRepository.ListFilter(reportType, statuses, overdue, clientId,
                search, orderBy, offset == null || offset < 0 ? 0 : offset, pageLimit, DateUtils.getLocalDateOfTenant())));
    }

    @GET
    @Path("{reportId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve an FIA report", operationId = "retrieveFiaReport", description = "With its alerts, transactions, "
            + "history and the customer's current details. preparedByYou says the signed-in user cannot approve or reject it.")
    public String retrieve(@PathParam("reportId") final Long reportId) {
        final AppUser user = context.authenticatedUser();
        user.validateHasReadPermission(FiaConstants.ENTITY);
        return toApiJsonSerializer.serialize(readService.retrieve(reportId, user.getId()));
    }

    @GET
    @Path("transactions")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Transactions a report can include", operationId = "listFiaCandidateTransactions", description = "The customer's "
            + "savings deposits and withdrawals and loan disbursements and repayments that are not reversed, newest first, at most 300. "
            + "fromDate and toDate as yyyy-MM-dd; default the last 90 days.")
    public String candidates(@QueryParam("clientId") final Long clientId, @QueryParam("fromDate") final String fromDate,
            @QueryParam("toDate") final String toDate) {
        context.authenticatedUser().validateHasReadPermission(FiaConstants.ENTITY);
        if (clientId == null) {
            throw new PlatformApiDataValidationException("validation.msg.fia.report.clientId.cannot.be.blank", "clientId is required",
                    "clientId");
        }
        return toApiJsonSerializer.serialize(readService.candidates(clientId, date("fromDate", fromDate), date("toDate", toDate)));
    }

    @GET
    @Path("party")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "The customer's details as a report gives them", operationId = "retrieveFiaParty", description = "Names, "
            + "identity documents and addresses read from the customer record, for the preview while a report is prepared.")
    public String party(@QueryParam("clientId") final Long clientId) {
        context.authenticatedUser().validateHasReadPermission(FiaConstants.ENTITY);
        if (clientId == null) {
            throw new PlatformApiDataValidationException("validation.msg.fia.report.clientId.cannot.be.blank", "clientId is required",
                    "clientId");
        }
        return toApiJsonSerializer.serialize(readService.party(clientId));
    }

    @GET
    @Path("alerts/{alertId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Reports that include a fraud engine alert", operationId = "listFiaReportsForAlert")
    public String reportsForAlert(@PathParam("alertId") final Long alertId) {
        context.authenticatedUser().validateHasReadPermission(FiaConstants.ENTITY);
        return toApiJsonSerializer.serialize(readService.reportsForAlert(alertId));
    }

    @POST
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Start a suspicious transaction report", operationId = "createFiaReport", description = "Body: reportType (STR), "
            + "clientId, suspicionFormedOn (with dateFormat and locale; default today), grounds, actionTaken, alerts [{alertId, snapshot}], "
            + "transactions [{accountType: SAVINGS or LOAN, transactionId}]. Starts as DRAFT; changes.reference and changes.dueOn are set.")
    public String create(@Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return toApiJsonSerializer
                .serialize(commandsSourceWritePlatformService.logCommandSource(FiaReportCommands.create(apiRequestBodyAsJson)));
    }

    @PUT
    @Path("{reportId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Change a draft or rejected report", operationId = "updateFiaReport", description = "Same fields as create, "
            + "except reportType; alerts and transactions, when sent, replace the lists. A rejected report goes back to DRAFT.")
    public String update(@PathParam("reportId") final Long reportId, @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return toApiJsonSerializer
                .serialize(commandsSourceWritePlatformService.logCommandSource(FiaReportCommands.update(reportId, apiRequestBodyAsJson)));
    }

    @DELETE
    @Path("{reportId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Delete a draft or rejected report", operationId = "deleteFiaReport")
    public String delete(@PathParam("reportId") final Long reportId) {
        return toApiJsonSerializer.serialize(commandsSourceWritePlatformService.logCommandSource(FiaReportCommands.delete(reportId)));
    }

    @POST
    @Path("{reportId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Move a report on", operationId = "actOnFiaReport", description = "command=submit (send for approval; body: note), "
            + "approve (by a user who did not prepare it; writes and stores the goAML XML; body: note), reject (body: reason), "
            + "markSubmitted (body: fiaReference, submittedOn with dateFormat and locale, note), exclude (a draft or rejected report: "
            + "body: accountType, transactionId, excluded true with a reason, or false to include the line again).")
    public String act(@PathParam("reportId") final Long reportId, @QueryParam("command") final String commandParam,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final String action = switch (commandParam == null ? "" : commandParam.toLowerCase(java.util.Locale.ROOT)) {
            case "submit" -> FiaConstants.ACTION_SUBMIT;
            case "approve" -> FiaConstants.ACTION_APPROVE;
            case "reject" -> FiaConstants.ACTION_REJECT;
            case "marksubmitted" -> FiaConstants.ACTION_MARKSUBMITTED;
            case "exclude" -> FiaConstants.ACTION_EXCLUDE;
            default -> throw new UnrecognizedQueryParamException("command", commandParam, "submit", "approve", "reject", "markSubmitted",
                    "exclude");
        };
        return toApiJsonSerializer.serialize(
                commandsSourceWritePlatformService.logCommandSource(FiaReportCommands.step(action, reportId, apiRequestBodyAsJson)));
    }

    @POST
    @Path("lctr/run")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Run the large cash transaction report", operationId = "runFiaLctr", description = "What the nightly FIA Large "
            + "Cash Transactions job does, for one day. Body: date (yyyy-MM-dd; default the previous business day). Builds the period's "
            + "report, builds it again while it is a draft or rejected (keeping excluded lines), and leaves it alone once sent for approval. "
            + "changes.outcome: CREATED, REBUILT, UNCHANGED or NONE. Needs RUN_FIALCTR.")
    public String runLctr(@Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return toApiJsonSerializer
                .serialize(commandsSourceWritePlatformService.logCommandSource(FiaReportCommands.runLctr(apiRequestBodyAsJson)));
    }

    @GET
    @Path("{reportId}/export")
    @Produces({ "application/xml", "text/csv", FiaReportReadService.XLSX })
    @Operation(summary = "Download a report", operationId = "exportFiaReport", description = "format=xml: the goAML XML stored at approval "
            + "(approved and submitted reports only). format=csv (default): the report, customer, transactions and alerts. format=xlsx: "
            + "the report and its transactions as an Excel workbook. Each download is written to the report's history.")
    public Response export(@PathParam("reportId") final Long reportId, @QueryParam("format") final String format) {
        final AppUser user = context.authenticatedUser();
        user.validateHasPermissionTo(FiaConstants.ACTION_EXPORT + "_" + FiaConstants.ENTITY);
        if (format != null && !format.isBlank() && !"xml".equalsIgnoreCase(format) && !"csv".equalsIgnoreCase(format)
                && !"xlsx".equalsIgnoreCase(format)) {
            throw new UnrecognizedQueryParamException("format", format, "xml", "csv", "xlsx");
        }
        final FiaReportReadService.Export export = readService.export(reportId, format, user.getId());
        return Response.ok(export.body(), export.contentType())
                .header("Content-Disposition", "attachment; filename=\"" + export.fileName() + "\"").build();
    }

    private static LocalDate date(String name, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new PlatformApiDataValidationException("validation.msg.fia.report." + name + ".invalid", name + " must be yyyy-MM-dd",
                    name, e, value);
        }
    }
}
