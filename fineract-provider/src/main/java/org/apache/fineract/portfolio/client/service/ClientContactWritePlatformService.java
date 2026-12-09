/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.service;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.portfolio.client.domain.Client;

public interface ClientContactWritePlatformService {

    CommandProcessingResult createClientContact(Long clientId, JsonCommand command);

    CommandProcessingResult addClientContacts(Client client, JsonCommand command);

    CommandProcessingResult updateClientContact(Long clientId, Long clientContactId, JsonCommand command);

    CommandProcessingResult deleteClientContact(Long clientId, Long clientContactId, Long commandId);
}
