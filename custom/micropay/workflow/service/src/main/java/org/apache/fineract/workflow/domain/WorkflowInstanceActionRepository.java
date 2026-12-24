/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkflowInstanceActionRepository extends JpaRepository<WorkflowInstanceAction, Long> {

    @Query("""
            SELECT COUNT(DISTINCT a.createdBy) FROM WorkflowInstanceAction a
            WHERE a.workflowInstance.id = :instanceId AND a.stageCode = :stageCode AND a.action = :action
            """)
    long countDistinctActorsByInstanceAndStageAndAction(@Param("instanceId") Long instanceId, @Param("stageCode") String stageCode,
            @Param("action") WorkflowApprovalAction action);

    boolean existsByWorkflowInstanceIdAndStageCodeAndActionAndCreatedBy(Long workflowInstanceId, String stageCode,
            WorkflowApprovalAction action, Long createdBy);

    /** Whether the user took this action at any stage other than the given one. */
    boolean existsByWorkflowInstanceIdAndStageCodeNotAndActionAndCreatedBy(Long workflowInstanceId, String stageCode,
            WorkflowApprovalAction action, Long createdBy);

    long countByWorkflowInstanceIdAndStageCodeAndAction(Long workflowInstanceId, String stageCode, WorkflowApprovalAction action);

    List<WorkflowInstanceAction> findByWorkflowInstanceIdAndStageCodeAndAction(Long workflowInstanceId, String stageCode,
            WorkflowApprovalAction action);
}
