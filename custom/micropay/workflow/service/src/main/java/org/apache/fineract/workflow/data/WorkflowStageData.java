/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.data;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@Schema(description = "One stage of a workflow definition")
public class WorkflowStageData {

    @Schema(description = "Stage id", example = "10")
    private final Long id;
    @Schema(description = "Stable stage code, unique within the definition", example = "REVIEW")
    private final String stageCode;
    @Schema(description = "Stage display name", example = "Branch review")
    private final String name;
    @Schema(description = "Kind of stage", example = "REVIEW", allowableValues = { "REVIEW", "APPROVAL", "VERIFICATION" })
    private final String stageType;
    @Schema(description = "Approvals required before the stage completes", example = "1")
    private final Integer requiredApprovals;
    @Schema(description = "When the stage is rejected", example = "ANY", allowableValues = { "ANY", "ALL", "THRESHOLD" })
    private final String rejectionPolicy;
    @Schema(description = "Rejections required when rejectionPolicy is THRESHOLD", example = "2")
    private final Integer rejectionThreshold;
    @Schema(description = "Unit of the stage expiry period", example = "DAYS", allowableValues = { "HOURS", "DAYS" })
    private final String expiryPeriodUnit;
    @Schema(description = "Length of the stage expiry period, in expiryPeriodUnit", example = "2")
    private final Integer expiryPeriodValue;
    @Schema(description = "True when the stage escalates after it expires", example = "false")
    private final Boolean escalationEnabled;
    @Schema(description = "Stage code to move to when the stage expires and escalation is enabled", example = "ESCALATED")
    private final String escalationTargetStageCode;
    @Schema(description = "True when an approver from another branch may act on this stage", example = "false")
    private final Boolean allowCrossBranchAccess;
    @Schema(description = "True when the same user cannot approve more than once on this stage", example = "true")
    private final Boolean requireDistinctApprover;
    @Schema(description = "Role id allowed to act on this stage", example = "3")
    private final Long roleId;
    @Schema(description = "Name of the role allowed to act on this stage", example = "Branch manager")
    private final String roleName;
    @Schema(description = "Actions enabled on this stage", example = "[\"APPROVE\", \"REJECT\"]")
    private final List<String> actions;
}
