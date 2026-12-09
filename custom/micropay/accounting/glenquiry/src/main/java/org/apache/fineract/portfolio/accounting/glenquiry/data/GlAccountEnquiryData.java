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

import java.math.BigDecimal;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class GlAccountEnquiryData {

    private final Long officeId;
    private final String officeName;
    private final Long departmentId;
    private final String departmentName;
    private final Long glAccountId;
    private final String glCode;
    private final String glAccountName;
    private final String currencyCode;
    private final BigDecimal balance;
    private final Boolean disabled;
    /** Chart classification: 1 asset, 2 liability, 3 equity, 4 income, 5 expense. */
    private final Integer type;
    /** Immediate chart parent. Null when the account has no parent. */
    private final Long parentGlAccountId;
    private final String parentGlCode;
    private final String parentGlAccountName;
}
