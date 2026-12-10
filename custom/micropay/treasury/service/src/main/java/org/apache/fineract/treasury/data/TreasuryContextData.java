/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.data;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** What treasury forms need from the platform, and the signed-in user's own commands awaiting a checker. */
public final class TreasuryContextData {

    private TreasuryContextData() {}

    /**
     * Defaults for treasury forms: the business date (for users who may not read it from the platform) and the base
     * currency.
     */
    @Schema(name = "TreasuryContextTemplate")
    public record Template(LocalDate businessDate, String baseCurrencyCode) {
    }

    /**
     * A treasury command the signed-in user made that awaits a checker. A create has no resourceId until approved.
     */
    public record PendingCommand(Long id, String actionName, String entityName, Long resourceId, Long subresourceId, String href,
            OffsetDateTime madeOnDate, String commandAsJson) {
    }
}
