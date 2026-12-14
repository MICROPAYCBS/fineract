/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.office.service;

import java.util.Map;

public interface OfficeExtensionWritePlatformService {

    /**
     * Saves the office's branch profile: the "branchProfile" object of an office create or update request. Returns the
     * changed fields; does nothing when it is null. A field the object leaves out keeps its value.
     */
    Map<String, Object> saveOrUpdate(Long officeId, Map<String, Object> branchProfile);
}
