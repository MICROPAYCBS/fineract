/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.department.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.organisation.office.data.OfficeData;

final class DepartmentApiResourceSwagger {

    private DepartmentApiResourceSwagger() {}

    @Schema(description = "GetDepartmentTemplateResponse")
    public static final class GetDepartmentTemplateResponse {

        private GetDepartmentTemplateResponse() {}

        @Schema(description = "Allowed values for the active flag")
        public List<EnumOptionData> activeOptions;
        @Schema(description = "Offices that can be linked to a department")
        public List<OfficeData> officeOptions;
    }
}
