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

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkflowInstanceRepository extends JpaRepository<WorkflowInstance, Long> {

    Optional<WorkflowInstance> findByCommandSourceId(Long commandSourceId);

    boolean existsByCommandSourceId(Long commandSourceId);

    long countByWorkflowDefinitionIdAndStatus(Long workflowDefinitionId, WorkflowInstanceStatus status);

    @Query("""
            SELECT wi FROM WorkflowInstance wi
            JOIN FETCH wi.workflowDefinition wd
            LEFT JOIN FETCH wd.stages stage
            LEFT JOIN FETCH stage.actions
            WHERE wi.commandSourceId = :commandSourceId
            """)
    Optional<WorkflowInstance> findByCommandSourceIdWithDefinitionGraph(@Param("commandSourceId") Long commandSourceId);
}
