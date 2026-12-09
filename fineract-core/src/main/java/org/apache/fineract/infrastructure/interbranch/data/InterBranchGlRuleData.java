/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.interbranch.data;

import java.io.Serial;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class InterBranchGlRuleData implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long leftOfficeId;
    private String leftOfficeName;
    private Long rightOfficeId;
    private String rightOfficeName;
    private Long glAccountId;
    private String glAccountName;
    private String glAccountCode;
    private String currencyCode;
    private String status;
}
