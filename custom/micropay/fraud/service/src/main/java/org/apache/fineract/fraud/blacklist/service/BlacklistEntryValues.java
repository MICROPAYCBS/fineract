/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.blacklist.service;

import java.time.LocalDate;
import java.util.Set;
import org.apache.fineract.fraud.blacklist.data.BlacklistFlag;
import org.apache.fineract.fraud.blacklist.data.BlacklistSourceType;

/**
 * The fields of a blacklist entry a user can set.
 */
public record BlacklistEntryValues(Long reasonId, Long categoryId, Long riskId, BlacklistSourceType sourceType, String reference,
        LocalDate startDate, LocalDate endDate, LocalDate reviewDate, Set<BlacklistFlag> flags, String comments) {
}
