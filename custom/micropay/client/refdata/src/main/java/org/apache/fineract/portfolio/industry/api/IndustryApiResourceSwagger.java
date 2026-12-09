/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.industry.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.apache.fineract.portfolio.sector.data.SectorData;

final class IndustryApiResourceSwagger {

    private IndustryApiResourceSwagger() {}

    @Schema(description = "GetIndustryTemplateResponse")
    public static final class GetIndustryTemplateResponse {

        private GetIndustryTemplateResponse() {}

        @Schema(description = "Allowed values for status", example = "[\"ACTIVE\", \"INACTIVE\"]")
        public List<String> statusOptions;
        @Schema(description = "Active sectors an industry can belong to")
        public List<SectorData> sectorOptions;
    }
}
