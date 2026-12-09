/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.subindustry.service;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.portfolio.subindustry.domain.SubIndustry;

public interface SubIndustryWritePlatformService {

    CommandProcessingResult createSubIndustry(JsonCommand command);

    CommandProcessingResult updateSubIndustry(Long subIndustryId, JsonCommand command);

    CommandProcessingResult deleteSubIndustry(Long subIndustryId, JsonCommand command);

    SubIndustry findWithNotFoundDetection(Long subIndustryId);
}
