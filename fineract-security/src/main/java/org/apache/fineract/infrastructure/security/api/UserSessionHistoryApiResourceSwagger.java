/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.security.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Page of two-factor session history. Session instants are epoch milliseconds.
 */
final class UserSessionHistoryApiResourceSwagger {

    private UserSessionHistoryApiResourceSwagger() {}

    @Schema(description = "Page of two-factor sessions, newest first")
    public static final class GetUserSessionHistoryResponse {

        private GetUserSessionHistoryResponse() {}

        @Schema(description = "Total sessions matching the filters, before paging", example = "1")
        public Integer totalFilteredRecords;
        @Schema(description = "Sessions on this page")
        public List<UserSessionsApiResourceSwagger.GetUserSessionResponse> pageItems;
    }
}
