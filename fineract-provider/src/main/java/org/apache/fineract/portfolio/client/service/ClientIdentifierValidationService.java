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

/**
 * Extension point for identity-type and "person must have an identifier" rules. The default
 * {@link NoOpClientIdentifierValidationService} accepts every identifier; a custom module may supply stricter checks.
 */
public interface ClientIdentifierValidationService {

    void validateDocumentKey(Long documentTypeId, String documentKey);

    void validateAtLeastOneIdentifierForPersonCreate(JsonElement clientCreateElement, Integer legalFormId);

    void validateAtLeastOneIdentifierForPersonClient(Long clientId, Integer legalFormId);
}
