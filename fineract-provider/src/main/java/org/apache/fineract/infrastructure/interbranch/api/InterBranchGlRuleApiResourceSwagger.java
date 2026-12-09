/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.interbranch.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

final class InterBranchGlRuleApiResourceSwagger {

    private InterBranchGlRuleApiResourceSwagger() {}

    @Schema(description = "GetInterBranchGlRuleTemplateResponse")
    public static final class GetInterBranchGlRuleTemplateResponse {

        private GetInterBranchGlRuleTemplateResponse() {}

        @Schema(description = "Allowed values for status", example = "[\"ACTIVE\", \"INACTIVE\"]")
        public List<String> statusOptions;
    }
}
