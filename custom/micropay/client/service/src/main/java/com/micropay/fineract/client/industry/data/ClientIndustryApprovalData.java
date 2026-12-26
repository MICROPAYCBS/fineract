/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.industry.data;

import java.time.OffsetDateTime;

/** An approval of one customer for one prohibited sub-industry. */
public record ClientIndustryApprovalData(Long id, Long subIndustryId, String subIndustryName, String reason, Long approvedByUserId,
        String approvedByUsername, OffsetDateTime approvedOn) {
}
