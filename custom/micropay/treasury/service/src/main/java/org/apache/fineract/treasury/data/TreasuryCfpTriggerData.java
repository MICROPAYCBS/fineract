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
import java.math.BigDecimal;
import java.util.List;

/** A contingency funding plan trigger with its actions. */
public record TreasuryCfpTriggerData(Long id, String code, String name, String conditionType, Long limitId, String metric, String level,
        BigDecimal survivalDays, String scenarioCode, String stage, String status, Long notifyRoleId, String description,
        List<Action> actions) {

    @Schema(name = "TreasuryCfpTriggerAction")

    public record Action(Long id, int seq, String description, Long ownerRoleId, Long ownerUserId, Long fundingLineId) {
    }
}
