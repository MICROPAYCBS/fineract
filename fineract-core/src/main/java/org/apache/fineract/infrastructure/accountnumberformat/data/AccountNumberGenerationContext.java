/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.accountnumberformat.data;

import java.io.Serializable;
import lombok.Builder;
import lombok.Getter;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberSequenceScope;
import org.apache.fineract.infrastructure.accountnumberformat.domain.CheckDigitAlgorithm;
import org.apache.fineract.infrastructure.accountnumberformat.domain.EntityAccountType;
import org.apache.fineract.organisation.office.domain.Office;

@Getter
@Builder
public class AccountNumberGenerationContext implements Serializable {

    private final EntityAccountType entityAccountType;
    private final Office office;
    private final String officeCode;
    private final String regionCode;
    private final String branchType;
    private final String productCode;
    private final String clientTypeCode;
    private final String entityTypeCode;
    private final String formatPattern;
    private final AccountNumberSequenceScope sequenceScope;
    private final CheckDigitAlgorithm checkDigitAlgorithm;
    private final boolean preview;
}
