/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.data;

import java.util.Map;

/**
 * One version of the scoring settings. DRAFT versions can be changed; activating one (by a user other than the one who
 * created or last changed it) retires the version in force.
 */
public record RiskSettingsData(Long id, int versionNo, String status, String description, Map<String, Object> settings, String createdBy,
        Long createdById, String createdOn, String lastModifiedBy, Long lastModifiedById, String lastModifiedOn, String activatedBy,
        String activatedOn) {
}
