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

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.fraud.engine.service.FraudEngineConnectionService;
import org.apache.fineract.fraud.engine.service.FraudEngineConstants;
import org.apache.fineract.fraud.hold.service.FraudHoldConstants;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Path("/v1/fraud/engine/connection")
@Component
@Tag(name = "Micropay Fraud Engine Connection", description = "The fraud engine's address and API key for this tenant. Only Fineract "
        + "holds the key; it is never returned.")
@RequiredArgsConstructor
@ConditionalOnProperty(value = FraudHoldConstants.MODULE_ENABLED_PROPERTY, havingValue = "true")
public class FraudEngineConnectionApiResource {

    private final PlatformSecurityContext context;
    private final FraudEngineConnectionService connectionService;
    private final DefaultToApiJsonSerializer<Object> toApiJsonSerializer;
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "The fraud engine connection", operationId = "getFraudEngineConnection", description = "baseUrl (\"\" when "
            + "none), apiKeySet, configured (a valid http(s) address and a key) and source: SETTING (stored here), PROPERTIES (no "
            + "address stored; the server's fineract.module.fraud.engine-url, then fineract.module.privacy.fraud-engine-url) or NONE. "
            + "Never returns the key.")
    public String get() {
        context.authenticatedUser().validateHasReadPermission(FraudEngineConstants.ENTITY);
        return toApiJsonSerializer.serialize(connectionService.current().toData());
    }

    @PUT
    @Consumes({ MediaType.APPLICATION_JSON })
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Change the fraud engine connection", operationId = "updateFraudEngineConnection", description = "Body: "
            + "baseUrl and/or apiKey. baseUrl \"\" clears it, otherwise an absolute http:// or https:// address without user name, "
            + "query or fragment, at most 500 characters. apiKey left out keeps it, \"\" clears it, otherwise at most 500 characters. "
            + "The key is masked in the audit trail; changes show baseUrl and apiKeyChanged, never the key.")
    public String update(@Parameter(hidden = true) final String apiRequestBodyAsJson) {
        return toApiJsonSerializer.serialize(commandsSourceWritePlatformService.logCommandSource(updateCommand(apiRequestBodyAsJson)));
    }

    /** Built here so the module needs no change to the shared command builder; the key is masked in the audit row. */
    static CommandWrapper updateCommand(String json) {
        return new CommandWrapper(null, null, null, null, null, FraudEngineConstants.ACTION_UPDATE, FraudEngineConstants.ENTITY, null, null,
                "/fraud/engine/connection", json == null || json.isBlank() ? "{}" : json, null, null, null, null, null, null, null, null,
                Set.of(FraudEngineConstants.API_KEY_PARAM));
    }
}
