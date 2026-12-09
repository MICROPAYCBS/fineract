/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.data;

import org.apache.fineract.scoring.domain.ScoringProductConfig;

public record ScoringProductConfigData(Long loanProductId, String scorecardCode, String mode) {

    public static ScoringProductConfigData from(final ScoringProductConfig config) {
        return new ScoringProductConfigData(config.getLoanProductId(), config.getScorecardCode(), config.getMode().name());
    }
}
