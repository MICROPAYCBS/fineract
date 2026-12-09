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

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.Set;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.organisation.office.domain.OfficeRepository;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.workflow.WorkflowTestFixtures;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowInstance;
import org.apache.fineract.workflow.domain.WorkflowStage;
import org.apache.fineract.workflow.exception.WorkflowRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkflowStageAuthorizationServiceTest {

    @Mock
    private OfficeRepository officeRepository;

    @Mock
    private AppUser actor;

    @InjectMocks
    private WorkflowStageAuthorizationService authorizationService;

    private CommandSource commandSource;
    private WorkflowInstance instance;
    private WorkflowStage stage;
    private Role branchManagerRole;
    private Role headOfficeRole;

    @BeforeEach
    void setUp() {
        commandSource = CommandSource.builder().actionName("APPROVE").entityName("LOAN").build();
        commandSource.setId(42L);

        final WorkflowDefinition definition = WorkflowTestFixtures.linearTwoStageDefinitionForApproveLoan();
        instance = WorkflowInstance.create(42L, definition, "BRANCH_MANAGER");
        stage = definition.findStageByCode("BRANCH_MANAGER").orElseThrow();

        branchManagerRole = new Role("Branch Manager", "Branch managers");
        branchManagerRole.setId(11L);
        headOfficeRole = new Role("Head Office", "Head office approvers");
        headOfficeRole.setId(22L);

        when(actor.hasAnyPermission(anyString())).thenReturn(true);
    }

    @Test
    void allowsActorWhenStageHasNoRoleRestriction() {
        assertThatCode(() -> authorizationService.validateActorMayApproveAtStage(commandSource, instance, actor, stage))
                .doesNotThrowAnyException();
    }

    @Test
    void allowsActorWhenStageRoleMatches() {
        stage.setRole(branchManagerRole);
        when(actor.getRoles()).thenReturn(Set.of(branchManagerRole));

        assertThatCode(() -> authorizationService.validateActorMayApproveAtStage(commandSource, instance, actor, stage))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsActorWhenStageRoleDoesNotMatch() {
        stage.setRole(branchManagerRole);
        when(actor.getRoles()).thenReturn(Set.of(headOfficeRole));

        assertThatThrownBy(() -> authorizationService.validateActorMayApproveAtStage(commandSource, instance, actor, stage))
                .isInstanceOf(WorkflowRuntimeException.class) //
                .hasMessageContaining("requires role Branch Manager");
    }

    @Test
    void rejectsActorOnRejectWhenStageRoleDoesNotMatch() {
        stage.setRole(branchManagerRole);
        when(actor.getRoles()).thenReturn(Set.of(headOfficeRole));

        assertThatThrownBy(() -> authorizationService.validateActorMayRejectAtStage(commandSource, instance, actor, stage))
                .isInstanceOf(WorkflowRuntimeException.class) //
                .hasMessageContaining("requires role Branch Manager");
    }
}
