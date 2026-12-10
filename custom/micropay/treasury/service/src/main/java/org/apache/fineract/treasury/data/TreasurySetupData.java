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
import java.util.List;

/** Onboarding: the tenant's client type, its template, and each checklist item with its status. */
public record TreasurySetupData(String clientType, String ruleSetCode, int done, int total, List<Item> items) {

    /** {@code status}: DONE, TODO or NOT_APPLICABLE. */
    @Schema(name = "TreasurySetupItem")
    public record Item(String code, String label, String status, String detail) {
    }

    /** A template a client type applies. */
    @Schema(name = "TreasurySetupTemplate")
    public record Template(String clientType, String ruleSetCode, String name, String returnFrequency, String description,
            boolean available, List<String> regulatoryLimits) {
    }
}
