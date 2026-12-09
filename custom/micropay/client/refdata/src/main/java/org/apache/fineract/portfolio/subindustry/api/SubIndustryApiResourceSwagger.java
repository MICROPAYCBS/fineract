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

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.apache.fineract.portfolio.industry.data.IndustryData;

final class SubIndustryApiResourceSwagger {

    private SubIndustryApiResourceSwagger() {}

    @Schema(description = "GetSubIndustryTemplateResponse")
    public static final class GetSubIndustryTemplateResponse {

        private GetSubIndustryTemplateResponse() {}

        @Schema(description = "Allowed values for status", example = "[\"ACTIVE\", \"INACTIVE\"]")
        public List<String> statusOptions;
        @Schema(description = "Active industries a sub-industry can belong to")
        public List<IndustryData> industryOptions;
    }
}
