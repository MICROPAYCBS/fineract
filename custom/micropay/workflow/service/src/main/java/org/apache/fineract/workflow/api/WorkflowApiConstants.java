/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.api;

public final class WorkflowApiConstants {

    private WorkflowApiConstants() {}

    public static final String WORKFLOW_DEFINITION_RESOURCE_NAME = "WORKFLOW_DEFINITION";

    public static final String MODULE_ENABLED_PROPERTY = "fineract.module.workflow.enabled";

    public static final String COMMAND_ACTIVATE = "activate";
    public static final String COMMAND_DEACTIVATE = "deactivate";

    public static final String TASK_PERMISSION_CODE_PARAM = "taskPermissionCode";
    public static final String NAME_PARAM = "name";
    public static final String DESCRIPTION_PARAM = "description";
    public static final String PRIORITY_PARAM = "priority";
    public static final String STAGES_PARAM = "stages";
    public static final String TRANSITIONS_PARAM = "transitions";

    public static final String STAGE_CODE_PARAM = "stageCode";
    public static final String STAGE_TYPE_PARAM = "stageType";
    public static final String REQUIRED_APPROVALS_PARAM = "requiredApprovals";
    public static final String REJECTION_POLICY_PARAM = "rejectionPolicy";
    public static final String REJECTION_THRESHOLD_PARAM = "rejectionThreshold";
    public static final String EXPIRY_PERIOD_UNIT_PARAM = "expiryPeriodUnit";
    public static final String EXPIRY_PERIOD_VALUE_PARAM = "expiryPeriodValue";
    public static final String ESCALATION_ENABLED_PARAM = "escalationEnabled";
    public static final String ESCALATION_TARGET_STAGE_CODE_PARAM = "escalationTargetStageCode";
    public static final String ALLOW_CROSS_BRANCH_ACCESS_PARAM = "allowCrossBranchAccess";
    public static final String REQUIRE_DISTINCT_APPROVER_PARAM = "requireDistinctApprover";
    public static final String ROLE_ID_PARAM = "roleId";
    public static final String ACTIONS_PARAM = "actions";

    public static final String FROM_STAGE_CODE_PARAM = "fromStageCode";
    public static final String TO_STAGE_CODE_PARAM = "toStageCode";
    public static final String SEQUENCE_NO_PARAM = "sequenceNo";
}
