/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.location.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.portfolio.location.service.LocationService;
import org.springframework.stereotype.Component;

@Path("/v1/locations")
@Component
@Tag(name = "Location", description = "The places of Uganda, from region to village, that an address is picked from (Micropay master data).")
@RequiredArgsConstructor
public class LocationApiResource {

    private final LocationService locationService;

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "List locations", operationId = "retrieveLocations", description = "Returns every place as one object, about 800 KB: "
            + "region, district, county, sub-county and parish names are nested keys, and each parish holds the array of its villages. "
            + "Available to every signed-in user.")
    @ApiResponse(responseCode = "200", description = "OK")
    public String retrieveAll() {
        return this.locationService.retrieveTree();
    }
}
