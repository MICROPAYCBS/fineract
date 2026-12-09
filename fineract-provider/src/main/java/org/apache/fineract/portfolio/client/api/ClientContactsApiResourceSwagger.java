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
import org.apache.fineract.portfolio.client.data.ContactTypeData;

final class ClientContactsApiResourceSwagger {

    private ClientContactsApiResourceSwagger() {}

    @Schema(description = "GetClientContactsTemplateResponse")
    public static final class GetClientContactsTemplateResponse {

        private GetClientContactsTemplateResponse() {}

        @Schema(description = "Active contact types that can be assigned to a client contact.", example = "[{\"id\":1,\"typeCode\":\"MOBILE\",\"typeName\":\"Mobile phone\"}]")
        public List<ContactTypeData> contactTypeOptions;
    }
}
