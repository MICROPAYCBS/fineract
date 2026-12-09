/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.sector.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.apache.fineract.portfolio.sector.data.SectorData;

final class SectorApiResourceSwagger {

    private SectorApiResourceSwagger() {}

    @Schema(description = "GetSectorTemplateResponse")
    public static final class GetSectorTemplateResponse {

        private GetSectorTemplateResponse() {}

        @Schema(description = "Allowed values for status", example = "[\"ACTIVE\", \"INACTIVE\"]")
        public List<String> statusOptions;
        @Schema(description = "Active sectors that can be chosen as parent")
        public List<SectorData> parentSectorOptions;
    }
}
