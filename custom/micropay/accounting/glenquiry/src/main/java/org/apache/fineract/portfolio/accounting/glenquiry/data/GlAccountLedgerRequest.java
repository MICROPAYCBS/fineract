/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glenquiry.data;

import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class GlAccountLedgerRequest {

    private final Long glAccountId;
    private final LocalDate startDate;
    private final LocalDate endDate;
    private final Long officeId;
    private final String currencyCode;
    /** Null = all departments; 0 = unassigned only. */
    private final Long departmentId;
}
