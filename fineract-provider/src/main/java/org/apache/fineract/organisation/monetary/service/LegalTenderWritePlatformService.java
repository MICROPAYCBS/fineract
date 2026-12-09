/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.monetary.service;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;

public interface LegalTenderWritePlatformService {

    CommandProcessingResult createLegalTender(String currencyCode, JsonCommand command);

    CommandProcessingResult updateLegalTender(String currencyCode, Long legalTenderId, JsonCommand command);

    CommandProcessingResult deleteLegalTender(String currencyCode, Long legalTenderId, JsonCommand command);
}
