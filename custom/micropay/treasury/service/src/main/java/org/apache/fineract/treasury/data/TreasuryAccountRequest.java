/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.data;

import java.math.BigDecimal;
import java.util.Set;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class TreasuryAccountRequest {

    private String code;
    private String name;
    private String accountType;
    private Long glAccountId;
    private Long officeId;
    private String currencyCode;
    private String counterpartyName;
    private String externalAccountNumber;
    private BigDecimal minBalance;
    private BigDecimal maxBalance;

    /** The parameters present in the request, so an update changes only those (an explicit null clears a field). */
    private transient Set<String> parametersPassed = Set.of();

    public boolean has(final String parameterName) {
        return this.parametersPassed.contains(parameterName);
    }
}
