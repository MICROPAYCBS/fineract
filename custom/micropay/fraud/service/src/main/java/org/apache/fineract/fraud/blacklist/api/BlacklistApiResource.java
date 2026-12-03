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
package org.apache.fineract.fraud.blacklist.api;

import com.micropay.fineract.platform.command.MicropayCommandWrapperBuilder;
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
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.Arrays;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.fraud.blacklist.data.BlacklistFlag;
import org.apache.fineract.fraud.blacklist.data.BlacklistSourceType;
import org.apache.fineract.fraud.blacklist.data.BlacklistStatus;
import org.apache.fineract.fraud.blacklist.service.BlacklistConstants;
import org.apache.fineract.fraud.blacklist.service.BlacklistReadService;
import org.apache.fineract.fraud.blacklist.service.BlacklistRepository.BlacklistFilter;
import org.apache.fineract.fraud.hold.service.FraudHoldConstants;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Path("/v1/clients/blacklist")
@Component
@Tag(name = "Micropay Blacklist", description = "The blacklist across all customers, the identification check run before a new "
        + "customer is created, and blacklist categories.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = FraudHoldConstants.MODULE_ENABLED_PROPERTY, havingValue = "true")
public class BlacklistApiResource {

    private final PlatformSecurityContext context;
    private final BlacklistReadService readService;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List blacklist entries", operationId = "retrieveBlacklistEntries", description = "Newest first, paged with "
            + "limit (default 50, at most 1000) and offset. Returns totalFilteredRecords and pageItems.")
    public String retrieveEntries(@QueryParam("status") @Parameter(description = "ACTIVE, PENDING_REVIEW or REMOVED") final String status,
            @QueryParam("categoryId") @Parameter(description = "categoryId") final Long categoryId,
            @QueryParam("reasonId") @Parameter(description = "reasonId") final Long reasonId,
            @QueryParam("sourceType") @Parameter(description = "MANUAL, WATCHLIST, FRAUD_ALERT, CREDIT_BUREAU or REGULATOR") final String sourceType,
            @QueryParam("flag") @Parameter(description = "only entries with this block or tag, e.g. blockWithdrawals or pep") final String flag,
            @QueryParam("inForce") @Parameter(description = "true: in force today; false: not in force") final Boolean inForce,
            @QueryParam("reviewDue") @Parameter(description = "true: open entries whose review date has arrived") final Boolean reviewDue,
            @QueryParam("officeId") @Parameter(description = "customer's office") final Long officeId,
            @QueryParam("search") @Parameter(description = "customer name, account number or reference") final String search,
            @QueryParam("limit") @Parameter(description = "limit") final Integer limit,
            @QueryParam("offset") @Parameter(description = "offset") final Integer offset) {
        context.authenticatedUser().validateHasReadPermission(BlacklistConstants.ENTITY_NAME);
        final BlacklistFlag blacklistFlag = flag == null || flag.isBlank() ? null : BlacklistFlag.fromParamName(flag.trim());
        if (flag != null && !flag.isBlank() && blacklistFlag == null) {
            throw new UnrecognizedQueryParamException("flag", flag,
                    (Object[]) Arrays.stream(BlacklistFlag.values()).map(BlacklistFlag::paramName).toArray(String[]::new));
        }
        final BlacklistFilter filter = new BlacklistFilter(parseEnum(BlacklistStatus.class, "status", status), categoryId, reasonId,
                parseEnum(BlacklistSourceType.class, "sourceType", sourceType), blacklistFlag, inForce, reviewDue, officeId, search,
                BlacklistReadService.limit(limit), BlacklistReadService.offset(offset));
        return toApiJsonSerializer.serialize(readService.retrieveEntries(filter));
    }

    @GET
    @Path("check")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Check an identification number against the blacklist", operationId = "checkBlacklistIdentifier", description = "Lists "
            + "existing customers holding this number who have a blacklist entry in force. blocksAccountOpening is true when one of "
            + "those entries blocks account opening. Open to users who may create customers.")
    public String check(@QueryParam("identifier") @Parameter(description = "identification number") final String identifier) {
        final AppUser user = context.authenticatedUser();
        if (user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "READ_" + BlacklistConstants.ENTITY_NAME,
                "CREATE_CLIENT")) {
            throw new NoAuthorizationException("User has no authority to check identifiers against the blacklist");
        }
        return toApiJsonSerializer.serialize(readService.check(identifier));
    }

    @GET
    @Path("categories")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List blacklist categories", operationId = "retrieveBlacklistCategories")
    public String retrieveCategories() {
        final AppUser user = context.authenticatedUser();
        if (user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "READ_" + BlacklistConstants.ENTITY_NAME,
                "READ_" + BlacklistConstants.CATEGORY_ENTITY_NAME)) {
            throw new NoAuthorizationException("User has no authority to read blacklist categories");
        }
        return toApiJsonSerializer.serialize(readService.retrieveCategories());
    }

    @GET
    @Path("categories/{categoryId}")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Retrieve a blacklist category", operationId = "retrieveBlacklistCategory")
    public String retrieveCategory(@PathParam("categoryId") @Parameter(description = "categoryId") final Long categoryId) {
        context.authenticatedUser().validateHasReadPermission(BlacklistConstants.CATEGORY_ENTITY_NAME);
        return toApiJsonSerializer.serialize(readService.retrieveCategory(categoryId));
    }

    @POST
    @Path("categories")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Create a blacklist category", operationId = "createBlacklistCategory", description = "Body: categoryCode, "
            + "optional description, riskLevel, regulatory and amlRelevant.")
    public String createCategory(@Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().createBlacklistCategory().withJson(apiRequestBodyAsJson)
                .build();
        final CommandProcessingResult result = commandsSourceWritePlatformService.logCommandSource(commandRequest);
        return toApiJsonSerializer.serialize(result);
    }

    @PUT
    @Path("categories/{categoryId}")
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Change a blacklist category", operationId = "updateBlacklistCategory")
    public String updateCategory(@PathParam("categoryId") @Parameter(description = "categoryId") final Long categoryId,
            @Parameter(hidden = true) final String apiRequestBodyAsJson) {
        final CommandWrapper commandRequest = new MicropayCommandWrapperBuilder().updateBlacklistCategory(categoryId)
                .withJson(apiRequestBodyAsJson).build();
        final CommandProcessingResult result = commandsSourceWritePlatformService.logCommandSource(commandRequest);
        return toApiJsonSerializer.serialize(result);
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String paramName, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        final String name = value.trim().toUpperCase(Locale.ROOT);
        return Arrays.stream(type.getEnumConstants()).filter(constant -> constant.name().equals(name)).findFirst()
                .orElseThrow(() -> new UnrecognizedQueryParamException(paramName, value, (Object[]) type.getEnumConstants()));
    }
}
