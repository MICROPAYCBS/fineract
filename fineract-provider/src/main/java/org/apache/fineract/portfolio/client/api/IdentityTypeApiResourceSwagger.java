/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;

final class IdentityTypeApiResourceSwagger {

    private IdentityTypeApiResourceSwagger() {}

    @Schema(description = "GetIdentityTypeTemplateResponse")
    public static final class GetIdentityTypeTemplateResponse {

        private GetIdentityTypeTemplateResponse() {}

        @Schema(description = "Code values from the Customer Identifier code list.", example = "[{\"id\":1,\"name\":\"National ID\"}]")
        public List<CodeValueData> codeValueOptions;

        @Schema(description = "Status options.", example = "[\"ACTIVE\",\"INACTIVE\"]")
        public List<String> statusOptions;
    }
}
