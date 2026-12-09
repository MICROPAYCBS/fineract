/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.service;

import java.util.List;
import org.apache.fineract.scoring.data.ScorecardData;
import org.apache.fineract.scoring.data.ScoringCharacteristicData;
import org.apache.fineract.scoring.data.ScoringDecisionData;
import org.apache.fineract.scoring.data.ScoringProductConfigData;

public interface ScoringReadPlatformService {

    List<ScorecardData> retrieveScorecards(String code, String status);

    ScorecardData retrieveScorecard(Long scorecardId);

    List<ScoringCharacteristicData> retrieveCharacteristics();

    ScoringProductConfigData retrieveProductConfig(Long loanProductId);

    List<ScoringDecisionData> retrieveDecisions(Long loanId, Long clientId);
}
