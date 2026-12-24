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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.service.ApprovalWorkflowDecision;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.workflow.WorkflowTestFixtures;
import org.apache.fineract.workflow.domain.WorkflowApprovalAction;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowDefinitionStatus;
import org.apache.fineract.workflow.domain.WorkflowInstance;
import org.apache.fineract.workflow.domain.WorkflowInstanceActionRepository;
import org.apache.fineract.workflow.domain.WorkflowInstanceRepository;
import org.apache.fineract.workflow.domain.WorkflowInstanceStatus;
import org.apache.fineract.workflow.exception.WorkflowRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkflowInstanceProcessServiceImplTest {

    @Mock
    private WorkflowTenantConfiguration tenantConfiguration;

    @Mock
    private WorkflowInstanceRepository workflowInstanceRepository;

    @Mock
    private WorkflowInstanceActionRepository workflowInstanceActionRepository;

    @Mock
    private WorkflowStageAuthorizationService stageAuthorizationService;

    @Mock
    private TerminalStageExecution terminalStageExecution;

    @Spy
    private WorkflowStageRouter stageRouter = WorkflowStageRouter.withoutSkips();

    @InjectMocks
    private WorkflowInstanceProcessServiceImpl service;

    private CommandSource commandSource;
    private AppUser checker;
    private WorkflowInstance instance;
    private WorkflowDefinition definition;

    @BeforeEach
    void setUp() {
        commandSource = CommandSource.builder().actionName("APPROVE").entityName("LOAN").build();
        commandSource.setId(42L);
        checker = org.mockito.Mockito.mock(AppUser.class);
        when(checker.getId()).thenReturn(99L);
        when(checker.isCheckerSuperUser()).thenReturn(false);

        definition = WorkflowTestFixtures.linearTwoStageDefinitionForApproveLoan();
        definition.setId(7L);
        definition.setStatus(WorkflowDefinitionStatus.ACTIVE);
        instance = WorkflowInstance.create(42L, definition, "BRANCH_MANAGER");
        instance.setId(1L);
    }

    @Test
    void returnsNotApplicableWhenEngineDisabled() {
        when(this.tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(false);

        assertEquals(ApprovalWorkflowDecision.NOT_APPLICABLE, this.service.processCheckerApprove(commandSource, checker));
    }

    @Test
    void superUserBypassesStagesOnApprove() {
        when(this.tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(true);
        when(checker.isCheckerSuperUser()).thenReturn(true);

        assertEquals(ApprovalWorkflowDecision.PROCEED_TO_EXECUTE, this.service.processCheckerApprove(commandSource, checker));
        verify(this.workflowInstanceRepository, never()).findByCommandSourceIdWithDefinitionGraph(any());
        verify(this.terminalStageExecution, never()).arm(any());
    }

    @Test
    void intermediateStageApprovalAdvancesInstance() {
        when(this.tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(true);
        when(this.workflowInstanceRepository.findByCommandSourceIdWithDefinitionGraph(42L)).thenReturn(Optional.of(instance));
        doNothing().when(this.stageAuthorizationService).validateActorMayApproveAtStage(eq(commandSource), eq(instance), eq(checker), any());
        when(this.workflowInstanceActionRepository.existsByWorkflowInstanceIdAndStageCodeAndActionAndCreatedBy(1L, "BRANCH_MANAGER",
                WorkflowApprovalAction.APPROVE, 99L)).thenReturn(false);
        when(this.workflowInstanceActionRepository.countDistinctActorsByInstanceAndStageAndAction(1L, "BRANCH_MANAGER",
                WorkflowApprovalAction.APPROVE)).thenReturn(1L);
        when(this.workflowInstanceRepository.saveAndFlush(any(WorkflowInstance.class))).thenAnswer(invocation -> invocation.getArgument(0));

        final ApprovalWorkflowDecision decision = this.service.processCheckerApprove(commandSource, checker);

        assertEquals(ApprovalWorkflowDecision.STAGE_RECORDED, decision);
        assertEquals("HEAD_OFFICE", instance.getCurrentStageCode());
        verify(this.workflowInstanceRepository).saveAndFlush(instance);
        verify(this.terminalStageExecution, never()).arm(any());
    }

    @Test
    void terminalStageApprovalProceedsToExecute() {
        instance.setCurrentStageCode("HEAD_OFFICE");
        when(this.tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(true);
        when(this.workflowInstanceRepository.findByCommandSourceIdWithDefinitionGraph(42L)).thenReturn(Optional.of(instance));
        doNothing().when(this.stageAuthorizationService).validateActorMayApproveAtStage(eq(commandSource), eq(instance), eq(checker),
                any());
        when(this.workflowInstanceActionRepository.existsByWorkflowInstanceIdAndStageCodeAndActionAndCreatedBy(1L, "HEAD_OFFICE",
                WorkflowApprovalAction.APPROVE, 99L)).thenReturn(false);
        when(this.workflowInstanceActionRepository.countDistinctActorsByInstanceAndStageAndAction(1L, "HEAD_OFFICE",
                WorkflowApprovalAction.APPROVE)).thenReturn(1L);

        final ApprovalWorkflowDecision decision = this.service.processCheckerApprove(commandSource, checker);

        assertEquals(ApprovalWorkflowDecision.PROCEED_TO_EXECUTE, decision);
        assertEquals(WorkflowInstanceStatus.IN_PROGRESS, instance.getStatus());
        verify(this.workflowInstanceRepository, never()).saveAndFlush(any());
        verify(this.terminalStageExecution).arm(1L);
    }

    @Test
    void skippedLaterStagesMakeCurrentStageTerminal() {
        doReturn(Set.of("HEAD_OFFICE")).when(this.stageRouter).stagesToSkip(commandSource, definition);
        when(this.tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(true);
        when(this.workflowInstanceRepository.findByCommandSourceIdWithDefinitionGraph(42L)).thenReturn(Optional.of(instance));
        doNothing().when(this.stageAuthorizationService).validateActorMayApproveAtStage(eq(commandSource), eq(instance), eq(checker),
                any());
        when(this.workflowInstanceActionRepository.existsByWorkflowInstanceIdAndStageCodeAndActionAndCreatedBy(1L, "BRANCH_MANAGER",
                WorkflowApprovalAction.APPROVE, 99L)).thenReturn(false);
        when(this.workflowInstanceActionRepository.countDistinctActorsByInstanceAndStageAndAction(1L, "BRANCH_MANAGER",
                WorkflowApprovalAction.APPROVE)).thenReturn(1L);

        final ApprovalWorkflowDecision decision = this.service.processCheckerApprove(commandSource, checker);

        assertEquals(ApprovalWorkflowDecision.PROCEED_TO_EXECUTE, decision);
        assertEquals("BRANCH_MANAGER", instance.getCurrentStageCode());
        verify(this.workflowInstanceRepository, never()).saveAndFlush(any());
        verify(this.terminalStageExecution).arm(1L);
    }

    @Test
    void failedExecutionLeavesTerminalStageRetryableForSameApprover() {
        instance.setCurrentStageCode("HEAD_OFFICE");
        when(this.tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(true);
        when(this.workflowInstanceRepository.findByCommandSourceIdWithDefinitionGraph(42L)).thenReturn(Optional.of(instance));
        doNothing().when(this.stageAuthorizationService).validateActorMayApproveAtStage(eq(commandSource), eq(instance), eq(checker),
                any());
        when(this.workflowInstanceActionRepository.existsByWorkflowInstanceIdAndStageCodeAndActionAndCreatedBy(1L, "HEAD_OFFICE",
                WorkflowApprovalAction.APPROVE, 99L)).thenReturn(true);
        when(this.workflowInstanceActionRepository.countDistinctActorsByInstanceAndStageAndAction(1L, "HEAD_OFFICE",
                WorkflowApprovalAction.APPROVE)).thenReturn(1L);

        final ApprovalWorkflowDecision decision = this.service.processCheckerApprove(commandSource, checker);

        assertEquals(ApprovalWorkflowDecision.PROCEED_TO_EXECUTE, decision);
        assertEquals(WorkflowInstanceStatus.IN_PROGRESS, instance.getStatus());
        verify(this.workflowInstanceActionRepository, never()).saveAndFlush(any());
        verify(this.terminalStageExecution).arm(1L);
    }

    @Test
    void duplicateApprovalOnIntermediateStageIsRejected() {
        when(this.tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(true);
        when(this.workflowInstanceRepository.findByCommandSourceIdWithDefinitionGraph(42L)).thenReturn(Optional.of(instance));
        doNothing().when(this.stageAuthorizationService).validateActorMayApproveAtStage(eq(commandSource), eq(instance), eq(checker), any());
        when(this.workflowInstanceActionRepository.existsByWorkflowInstanceIdAndStageCodeAndActionAndCreatedBy(1L, "BRANCH_MANAGER",
                WorkflowApprovalAction.APPROVE, 99L)).thenReturn(true);

        final WorkflowRuntimeException exception = assertThrows(WorkflowRuntimeException.class,
                () -> this.service.processCheckerApprove(commandSource, checker));

        assertEquals("error.msg.workflow.instance.duplicate.approval", exception.getGlobalisationMessageCode());
        verify(this.terminalStageExecution, never()).arm(any());
    }

    @Test
    void whoApprovedAnotherStageCannotApproveThisOneWhenTheSettingIsOn() {
        checkerApprovedTheFirstOfTwoStages();
        when(this.tenantConfiguration.isDifferentApproverPerStageRequired()).thenReturn(true);

        final WorkflowRuntimeException exception = assertThrows(WorkflowRuntimeException.class,
                () -> this.service.processCheckerApprove(commandSource, checker));

        assertEquals("error.msg.workflow.instance.different.approver.required", exception.getGlobalisationMessageCode());
        verify(this.workflowInstanceActionRepository, never()).saveAndFlush(any());
        verify(this.terminalStageExecution, never()).arm(any());
    }

    @Test
    void theSameUserMayApproveEveryStageWhenTheSettingIsOff() {
        checkerApprovedTheFirstOfTwoStages();

        assertEquals(ApprovalWorkflowDecision.PROCEED_TO_EXECUTE, this.service.processCheckerApprove(commandSource, checker));
    }

    @Test
    void anotherUserMayApproveTheNextStageWhenTheSettingIsOn() {
        checkerApprovedTheFirstOfTwoStages();
        when(this.tenantConfiguration.isDifferentApproverPerStageRequired()).thenReturn(true);
        when(checker.getId()).thenReturn(100L);

        assertEquals(ApprovalWorkflowDecision.PROCEED_TO_EXECUTE, this.service.processCheckerApprove(commandSource, checker));
    }

    @Test
    void whoApprovedAnotherStageMayStillRejectWhenTheSettingIsOn() {
        checkerApprovedTheFirstOfTwoStages();
        when(this.tenantConfiguration.isDifferentApproverPerStageRequired()).thenReturn(true);
        when(this.workflowInstanceActionRepository.countByWorkflowInstanceIdAndStageCodeAndAction(1L, "HEAD_OFFICE",
                WorkflowApprovalAction.REJECT)).thenReturn(1L);

        assertEquals(ApprovalWorkflowDecision.WORKFLOW_REJECTED, this.service.processCheckerReject(commandSource, checker));
    }

    /** The last approval is already recorded, so only its failed execution is repeated. */
    @Test
    void aFailedExecutionCanBeRetriedEvenIfTheSettingWasTurnedOnLater() {
        checkerApprovedTheFirstOfTwoStages();
        when(this.tenantConfiguration.isDifferentApproverPerStageRequired()).thenReturn(true);
        when(this.workflowInstanceActionRepository.existsByWorkflowInstanceIdAndStageCodeAndActionAndCreatedBy(1L, "HEAD_OFFICE",
                WorkflowApprovalAction.APPROVE, 99L)).thenReturn(true);

        assertEquals(ApprovalWorkflowDecision.PROCEED_TO_EXECUTE, this.service.processCheckerApprove(commandSource, checker));
    }

    private void checkerApprovedTheFirstOfTwoStages() {
        instance.setCurrentStageCode("HEAD_OFFICE");
        when(this.tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(true);
        when(this.workflowInstanceRepository.findByCommandSourceIdWithDefinitionGraph(42L)).thenReturn(Optional.of(instance));
        when(this.workflowInstanceActionRepository.existsByWorkflowInstanceIdAndStageCodeNotAndActionAndCreatedBy(1L, "HEAD_OFFICE",
                WorkflowApprovalAction.APPROVE, 99L)).thenReturn(true);
        when(this.workflowInstanceActionRepository.countDistinctActorsByInstanceAndStageAndAction(1L, "HEAD_OFFICE",
                WorkflowApprovalAction.APPROVE)).thenReturn(1L);
    }

    @Test
    void rejectWithAnyPolicyRejectsWorkflow() {
        when(this.tenantConfiguration.isApprovalWorkflowsEnabled()).thenReturn(true);
        when(this.workflowInstanceRepository.findByCommandSourceIdWithDefinitionGraph(42L)).thenReturn(Optional.of(instance));
        doNothing().when(this.stageAuthorizationService).validateActorMayRejectAtStage(eq(commandSource), eq(instance), eq(checker), any());
        when(this.workflowInstanceActionRepository.countByWorkflowInstanceIdAndStageCodeAndAction(1L, "BRANCH_MANAGER",
                WorkflowApprovalAction.REJECT)).thenReturn(1L);
        when(this.workflowInstanceRepository.saveAndFlush(any(WorkflowInstance.class))).thenAnswer(invocation -> invocation.getArgument(0));

        final ApprovalWorkflowDecision decision = this.service.processCheckerReject(commandSource, checker);

        assertEquals(ApprovalWorkflowDecision.WORKFLOW_REJECTED, decision);
        assertEquals(WorkflowInstanceStatus.REJECTED, instance.getStatus());
        verify(this.terminalStageExecution, never()).arm(any());
    }
}
