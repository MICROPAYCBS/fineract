/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.commands.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.apache.fineract.commands.data.AuditData;

final class AuditsApiResourceSwagger {

    private AuditsApiResourceSwagger() {}

    @Schema(description = "GetAuditsPagedResponse")
    public static final class GetAuditsPagedResponse {

        private GetAuditsPagedResponse() {}

        @Schema(description = "Number of rows after filters. On a paged response this is the page size.")
        public Integer totalFilteredRecords;
        @Schema(description = "Audit rows in this page")
        public List<AuditData> pageItems;
    }
}
