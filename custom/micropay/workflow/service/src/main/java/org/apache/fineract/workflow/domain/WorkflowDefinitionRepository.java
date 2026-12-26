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
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkflowDefinitionRepository
        extends JpaRepository<WorkflowDefinition, Long>, JpaSpecificationExecutor<WorkflowDefinition> {

    List<WorkflowDefinition> findByTaskPermissionCode(String taskPermissionCode);

    List<WorkflowDefinition> findByStatus(WorkflowDefinitionStatus status);

    List<WorkflowDefinition> findByTaskPermissionCodeAndStatus(String taskPermissionCode, WorkflowDefinitionStatus status);

    @Query("SELECT wd FROM WorkflowDefinition wd WHERE wd.taskPermissionCode = :taskPermissionCode AND wd.status = org.apache.fineract.workflow.domain.WorkflowDefinitionStatus.ACTIVE ORDER BY wd.priority DESC, wd.id ASC")
    List<WorkflowDefinition> findActiveByTaskPermissionCodeOrderByPriorityDesc(@Param("taskPermissionCode") String taskPermissionCode);

    boolean existsByTaskPermissionCodeAndNameIgnoreCase(String taskPermissionCode, String name);

    boolean existsByTaskPermissionCodeAndNameIgnoreCaseAndIdNot(String taskPermissionCode, String name, Long id);
}
