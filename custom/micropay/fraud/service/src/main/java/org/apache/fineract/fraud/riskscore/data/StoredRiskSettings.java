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

/**
 * A settings version as the services work with it.
 */
public record StoredRiskSettings(Long id, int versionNo, String status, String description, RiskScoreSettings settings, Long createdBy,
        Long lastModifiedBy) {
}
