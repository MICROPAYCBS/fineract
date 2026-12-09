/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.customerclass.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.apache.fineract.portfolio.customerclass.data.CustomerClassData;
import org.apache.fineract.portfolio.customerclass.data.CustomerClassTemplateData;

final class CustomerClassApiResourceSwagger {

    private CustomerClassApiResourceSwagger() {}

    @Schema(description = "GetCustomerClassTemplateResponse")
    public static final class GetCustomerClassTemplateResponse {

        private GetCustomerClassTemplateResponse() {}

        @Schema(description = "Customer types allowed on create.", example = "[\"GROUP\",\"JOINT\"]")
        public List<String> customerTypeOptions;

        @Schema(description = "Legal form options. id 1 is Person and id 2 is Entity.", example = "[{\"id\":1,\"name\":\"Person\"}]")
        public List<CustomerClassTemplateData.LegalFormOption> legalFormOptions;

        @Schema(description = "Risk level options.", example = "[\"LOW\",\"MEDIUM\",\"HIGH\"]")
        public List<String> riskLevelOptions;

        @Schema(description = "KYC level options.", example = "[\"BASIC\",\"STANDARD\",\"ENHANCED\"]")
        public List<String> kycLevelOptions;

        @Schema(description = "Status options.", example = "[\"ACTIVE\",\"INACTIVE\"]")
        public List<String> statusOptions;

        @Schema(description = "Active restriction options.", example = "[{\"id\":1,\"restrictionCode\":\"NONE\",\"restrictionName\":\"No restriction\"}]")
        public List<CustomerClassTemplateData.RestrictionOption> restrictionOptions;
    }

    @Schema(description = "GetCustomerClassWithTemplateResponse")
    public static final class GetCustomerClassWithTemplateResponse {

        private GetCustomerClassWithTemplateResponse() {}

        @Schema(description = "Customer types allowed on create.", example = "[\"GROUP\",\"JOINT\"]")
        public List<String> customerTypeOptions;

        @Schema(description = "Legal form options. id 1 is Person and id 2 is Entity.", example = "[{\"id\":1,\"name\":\"Person\"}]")
        public List<CustomerClassTemplateData.LegalFormOption> legalFormOptions;

        @Schema(description = "Risk level options.", example = "[\"LOW\",\"MEDIUM\",\"HIGH\"]")
        public List<String> riskLevelOptions;

        @Schema(description = "KYC level options.", example = "[\"BASIC\",\"STANDARD\",\"ENHANCED\"]")
        public List<String> kycLevelOptions;

        @Schema(description = "Status options.", example = "[\"ACTIVE\",\"INACTIVE\"]")
        public List<String> statusOptions;

        @Schema(description = "Active restriction options.", example = "[{\"id\":1,\"restrictionCode\":\"NONE\",\"restrictionName\":\"No restriction\"}]")
        public List<CustomerClassTemplateData.RestrictionOption> restrictionOptions;

        @Schema(description = "The customer class being edited.", example = "{\"id\":1,\"classCode\":\"RETAIL\"}")
        public CustomerClassData customerClass;
    }
}
