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
import org.apache.commons.lang3.StringUtils;

@Getter
@Builder
public class GlAccountEnquiryRequest {

    private final String glPrefix;
    private final String ledgerNumber;
    private final Long officeId;
    /** Null = all departments; 0 = unassigned only. */
    private final Long departmentId;
    private final String currencyCode;
    private final Boolean disabled;
    private final String description;
    /** Result modifier only — omitted/true excludes zero balances; false includes them. Not a search criterion. */
    private final Boolean excludeZeroBalance;
    /**
     * Balance cut-off. Null means the tenant business date. Entries on or before this day are included. Not a search
     * criterion.
     */
    private final LocalDate asOfDate;
    /** Chart classification 1–5. Null means every type. A search criterion. */
    private final Integer type;

    public boolean hasAnyFilter() {
        return StringUtils.isNotBlank(this.glPrefix) //
                || StringUtils.isNotBlank(this.ledgerNumber) //
                || this.officeId != null //
                || this.departmentId != null //
                || StringUtils.isNotBlank(this.currencyCode) //
                || this.disabled != null //
                || StringUtils.isNotBlank(this.description) //
                || this.type != null;
    }

    /** Default ON: exclude zeros unless the client explicitly sends false. */
    public boolean shouldExcludeZeroBalance() {
        return !Boolean.FALSE.equals(this.excludeZeroBalance);
    }
}
