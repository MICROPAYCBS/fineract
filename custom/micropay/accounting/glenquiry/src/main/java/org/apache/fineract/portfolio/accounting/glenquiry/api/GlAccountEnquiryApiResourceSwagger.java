/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glenquiry.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

final class GlAccountEnquiryApiResourceSwagger {

    private GlAccountEnquiryApiResourceSwagger() {}

    @Schema(description = "GetGlAccountEnquiryResponse")
    public static final class GetGlAccountEnquiryResponse {

        private GetGlAccountEnquiryResponse() {}

        @Schema(example = "1")
        public Long officeId;
        @Schema(example = "Head Office")
        public String officeName;
        @Schema(example = "2")
        public Long departmentId;
        @Schema(example = "Information Technology")
        public String departmentName;
        @Schema(example = "15")
        public Long glAccountId;
        @Schema(example = "100001")
        public String glCode;
        @Schema(example = "Cash on Hand")
        public String glAccountName;
        @Schema(example = "UGX")
        public String currencyCode;
        @Schema(example = "1250000.00")
        public BigDecimal balance;
        @Schema(example = "false")
        public Boolean disabled;
        @Schema(example = "1", description = "1 asset, 2 liability, 3 equity, 4 income, 5 expense")
        public Integer type;
        @Schema(example = "10", description = "Immediate chart parent. Null when the account has no parent.")
        public Long parentGlAccountId;
        @Schema(example = "4000")
        public String parentGlCode;
        @Schema(example = "Sales of product income")
        public String parentGlAccountName;
    }
}
