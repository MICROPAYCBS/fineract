/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.customerclass.data;

import io.swagger.v3.oas.annotations.media.Schema;
import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Customer class template option lists")
public class CustomerClassTemplateData implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "Customer types allowed on create.", example = "[\"GROUP\",\"JOINT\"]")
    private List<String> customerTypeOptions;

    @Schema(description = "Legal form options.", example = "[{\"id\":1,\"name\":\"Person\"},{\"id\":2,\"name\":\"Entity\"}]")
    private List<LegalFormOption> legalFormOptions;

    @Schema(description = "Risk level options.", example = "[\"LOW\",\"MEDIUM\",\"HIGH\"]")
    private List<String> riskLevelOptions;

    @Schema(description = "KYC level options.", example = "[\"BASIC\",\"STANDARD\",\"ENHANCED\"]")
    private List<String> kycLevelOptions;

    @Schema(description = "Status options.", example = "[\"ACTIVE\",\"INACTIVE\"]")
    private List<String> statusOptions;

    @Schema(description = "Active restriction options.", example = "[{\"id\":1,\"restrictionCode\":\"NONE\",\"restrictionName\":\"No restriction\"}]")
    private List<RestrictionOption> restrictionOptions;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Schema(description = "Legal form option")
    public static class LegalFormOption implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        @Schema(description = "Legal form identifier. 1 is Person and 2 is Entity.", example = "1")
        private Integer id;

        @Schema(description = "Legal form name.", example = "Person")
        private String name;
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Schema(description = "Restriction option")
    public static class RestrictionOption implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        @Schema(description = "Restriction identifier.", example = "1")
        private Long id;

        @Schema(description = "Restriction code.", example = "NONE")
        private String restrictionCode;

        @Schema(description = "Restriction name.", example = "No restriction")
        private String restrictionName;
    }
}
