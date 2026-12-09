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

/**
 * Response models for a user's two-factor sessions. ZonedDateTime is epoch milliseconds.
 */
final class UserSessionsApiResourceSwagger {

    private UserSessionsApiResourceSwagger() {}

    @Schema(description = "A two-factor session. The token value is never returned.")
    public static final class GetUserSessionResponse {

        private GetUserSessionResponse() {}

        @Schema(description = "Session id", example = "15")
        public Long id;
        @Schema(description = "User id", example = "1")
        public Long userId;
        @Schema(description = "Username", example = "mifos")
        public String username;
        @Schema(description = "Session valid-from instant, as epoch milliseconds", example = "1710000000000")
        public Long validFrom;
        @Schema(description = "Session valid-to instant, as epoch milliseconds", example = "1710003600000")
        public Long validTo;
        @Schema(description = "Client IP address recorded at login", example = "203.0.113.10")
        public String ipAddress;
        @Schema(description = "User agent recorded at login", example = "Mozilla/5.0")
        public String userAgent;
        @Schema(description = "True while the session is still enabled and inside its validity window", example = "true")
        public Boolean active;
        @Schema(description = "Why the session was revoked. Omitted while the session is still enabled.", example = "REVOKED_BY_ADMIN")
        public String revocationReason;
    }

    @Schema(description = "Command result after a session is revoked")
    public static final class PostRevokeUserSessionResponse {

        private PostRevokeUserSessionResponse() {}

        @Schema(description = "Maker-checker command id", example = "42")
        public Long commandId;
        @Schema(description = "Revoked session id. On a held command the session is still active.", example = "15")
        public Long resourceId;
        @Schema(description = "True when maker-checker held the command and rolled the transaction back", example = "true")
        public Boolean rollbackTransaction;
    }
}
