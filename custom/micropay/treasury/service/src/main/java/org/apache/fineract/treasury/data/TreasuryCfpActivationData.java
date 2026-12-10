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
import java.util.List;

/** A trigger that fired, with its stage and actions. */
public record TreasuryCfpActivationData(Long id, Long triggerId, String triggerCode, String stage, String sourceType, Long sourceId,
        LocalDate asOfDate, String currencyCode, Long officeId, String scenarioCode, String detail, int occurrences, String status,
        Long openedBy, OffsetDateTime openedOnUtc, Long closedBy, OffsetDateTime closedOnUtc, String closeComment, List<Action> actions) {

    @Schema(name = "TreasuryCfpActivationAction")

    public record Action(Long id, int seq, String description, Long ownerRoleId, Long ownerUserId, Long fundingLineId, String status,
            Long completedBy, OffsetDateTime completedOnUtc, String comment) {
    }
}
