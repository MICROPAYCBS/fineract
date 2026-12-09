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
import org.apache.fineract.infrastructure.core.data.EnumOptionData;

final class ClientTitleApiResourceSwagger {

    private ClientTitleApiResourceSwagger() {}

    @Schema(description = "GetClientTitleTemplateResponse")
    public static final class GetClientTitleTemplateResponse {

        private GetClientTitleTemplateResponse() {}

        @Schema(description = "Gender options. id 1 is Male (code gender.male) and id 2 is Female (code gender.female).", example = "[{\"id\":1,\"code\":\"gender.male\",\"value\":\"Male\"}]")
        public List<EnumOptionData> genderOptions;

        @Schema(description = "Status options.", example = "[\"ACTIVE\",\"INACTIVE\"]")
        public List<String> statusOptions;
    }
}
