/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;

public interface TreasuryTransferWritePlatformService {

    CommandProcessingResult createTransfer(JsonCommand command);

    CommandProcessingResult approveTransfer(Long transferId, JsonCommand command);

    CommandProcessingResult sendTransfer(Long transferId, JsonCommand command);

    CommandProcessingResult receiveTransfer(Long transferId, JsonCommand command);

    CommandProcessingResult cancelTransfer(Long transferId, JsonCommand command);

    CommandProcessingResult reverseTransfer(Long transferId, JsonCommand command);
}
