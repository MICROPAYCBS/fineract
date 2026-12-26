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

import java.util.List;

/**
 * Where a customer stands with its sub-industry.
 *
 * @param approvalRequired
 *            whether the institution has switched the rule on
 * @param prohibited
 *            whether the customer's sub-industry, or the industry above it, is prohibited
 * @param approved
 *            whether the customer has an approval for the sub-industry it has now
 */
public record ClientIndustryStatusData(Long clientId, boolean approvalRequired, Long subIndustryId, String subIndustryName,
        boolean prohibited, boolean approved, List<ClientIndustryApprovalData> approvals) {
}
