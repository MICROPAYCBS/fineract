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
import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class GlAccountLedgerData {

    private final Long glAccountId;
    private final String glCode;
    private final String glAccountName;
    private final Long officeId;
    private final String officeName;
    private final Long departmentId;
    private final String departmentName;
    private final String currencyCode;
    private final LocalDate startDate;
    private final LocalDate endDate;
    private final GlAccountLedgerSummaryData summary;
    private final List<GlAccountLedgerEntryData> entries;
}
