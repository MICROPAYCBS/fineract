/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.service;

import static org.apache.fineract.workflow.WorkflowTestFixtures.definition;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowDefinitionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkflowSelectionServiceImplTest {

    @Mock
    private WorkflowDefinitionRepository repository;

    @Mock
    private WorkflowTenantConfiguration tenantConfiguration;

    @InjectMocks
    private WorkflowSelectionServiceImpl selectionService;

    private WorkflowDefinition highPriorityWorkflow;
    private WorkflowDefinition lowPriorityWorkflow;

    @BeforeEach
    void setUp() {
        // Repository returns ACTIVE definitions ordered by priority DESC (at most one ACTIVE per task is enforced).
        highPriorityWorkflow = definition("CREATE_LOAN", "Primary Loan Approval", 20);
        lowPriorityWorkflow = definition("CREATE_LOAN", "Fallback Loan Approval", 10);
        lenient().when(tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(true);
    }

    @Test
    void noWorkflowIsSelectedWhenTenantConfigurationIsDisabled() {
        when(tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(false);

        final Optional<WorkflowDefinition> selected = selectionService.selectWorkflow("CREATE_LOAN");

        assertThat(selected).isEmpty();
        verifyNoInteractions(repository);
    }

    @Test
    void highestPriorityActiveWorkflowIsSelected() {
        when(repository.findActiveByTaskPermissionCodeOrderByPriorityDesc("CREATE_LOAN"))
                .thenReturn(List.of(highPriorityWorkflow, lowPriorityWorkflow));

        final Optional<WorkflowDefinition> selected = selectionService.selectWorkflow("CREATE_LOAN");

        assertThat(selected).containsSame(highPriorityWorkflow);
    }

    @Test
    void singleActiveWorkflowIsSelected() {
        when(repository.findActiveByTaskPermissionCodeOrderByPriorityDesc("CREATE_LOAN")).thenReturn(List.of(lowPriorityWorkflow));

        final Optional<WorkflowDefinition> selected = selectionService.selectWorkflow("CREATE_LOAN");

        assertThat(selected).containsSame(lowPriorityWorkflow);
    }

    @Test
    void noActiveWorkflowsYieldsEmpty() {
        when(repository.findActiveByTaskPermissionCodeOrderByPriorityDesc("CREATE_LOAN")).thenReturn(List.of());

        final Optional<WorkflowDefinition> selected = selectionService.selectWorkflow("CREATE_LOAN");

        assertThat(selected).isEmpty();
    }
}
