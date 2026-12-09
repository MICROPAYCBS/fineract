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

import com.google.gson.JsonElement;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;

/**
 * Default when no custom identity-type rules are installed: identifiers are not validated beyond the upstream checks.
 */
@Service
@ConditionalOnMissingBean(value = ClientIdentifierValidationService.class, ignored = NoOpClientIdentifierValidationService.class)
public class NoOpClientIdentifierValidationService implements ClientIdentifierValidationService {

    @Override
    public void validateDocumentKey(final Long documentTypeId, final String documentKey) {
        // no-op
    }

    @Override
    public void validateAtLeastOneIdentifierForPersonCreate(final JsonElement clientCreateElement, final Integer legalFormId) {
        // no-op
    }

    @Override
    public void validateAtLeastOneIdentifierForPersonClient(final Long clientId, final Integer legalFormId) {
        // no-op
    }
}
