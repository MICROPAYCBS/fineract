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

import static org.apache.fineract.workflow.api.WorkflowApiConstants.MODULE_ENABLED_PROPERTY;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.service.ApprovalWorkflowDecision;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.workflow.domain.WorkflowApprovalAction;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowInstance;
import org.apache.fineract.workflow.domain.WorkflowInstanceAction;
import org.apache.fineract.workflow.domain.WorkflowInstanceActionRepository;
import org.apache.fineract.workflow.domain.WorkflowInstanceRepository;
import org.apache.fineract.workflow.domain.WorkflowInstanceStatus;
import org.apache.fineract.workflow.domain.WorkflowStage;
import org.apache.fineract.workflow.exception.WorkflowRuntimeException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class WorkflowInstanceProcessServiceImpl implements WorkflowInstanceProcessService {

    private final WorkflowTenantConfiguration tenantConfiguration;
    private final WorkflowInstanceRepository workflowInstanceRepository;
    private final WorkflowInstanceActionRepository workflowInstanceActionRepository;
    private final WorkflowStageAuthorizationService stageAuthorizationService;
    private final TerminalStageExecution terminalStageExecution;
    private final WorkflowStageRouter stageRouter;

    @Override
    @Transactional
    public ApprovalWorkflowDecision processCheckerApprove(final CommandSource commandSource, final AppUser checker) {
        if (!this.tenantConfiguration.isApprovalWorkflowsEnabled()) {
            return ApprovalWorkflowDecision.NOT_APPLICABLE;
        }
        if (checker.isCheckerSuperUser()) {
            return ApprovalWorkflowDecision.PROCEED_TO_EXECUTE;
        }

        final WorkflowInstance instance = findInProgressInstance(commandSource.getId());
        if (instance == null) {
            return ApprovalWorkflowDecision.NOT_APPLICABLE;
        }

        final WorkflowDefinition definition = instance.getWorkflowDefinition();
        definition.getTransitions().size();
        final WorkflowStage currentStage = definition.findStageByCode(instance.getCurrentStageCode())
                .orElseThrow(() -> new WorkflowRuntimeException("stage.not.found",
                        "Workflow stage " + instance.getCurrentStageCode() + " is not defined", instance.getCurrentStageCode()));

        this.stageAuthorizationService.validateActorMayApproveAtStage(commandSource, instance, checker, currentStage);

        final boolean alreadyApproved = this.workflowInstanceActionRepository.existsByWorkflowInstanceIdAndStageCodeAndActionAndCreatedBy(
                instance.getId(), instance.getCurrentStageCode(), WorkflowApprovalAction.APPROVE, checker.getId());
        if (alreadyApproved) {
            // This transaction commits before the held command runs. A previous terminal approval may already be
            // recorded while the command is still awaiting approval because execution failed.
            if (isRetryableTerminalExecution(commandSource, definition, instance, currentStage)) {
                this.terminalStageExecution.arm(instance.getId());
                return ApprovalWorkflowDecision.PROCEED_TO_EXECUTE;
            }
            throw new WorkflowRuntimeException("duplicate.approval", "User has already approved at stage " + instance.getCurrentStageCode(),
                    instance.getCurrentStageCode());
        }
        requireDifferentApproverPerStage(instance, checker);

        recordAction(instance, instance.getCurrentStageCode(), WorkflowApprovalAction.APPROVE, null);

        final long approvalCount = this.workflowInstanceActionRepository.countDistinctActorsByInstanceAndStageAndAction(instance.getId(),
                instance.getCurrentStageCode(), WorkflowApprovalAction.APPROVE);
        if (approvalCount < currentStage.getRequiredApprovals()) {
            return ApprovalWorkflowDecision.STAGE_RECORDED;
        }

        // The next stage is the next one that applies to this command; stages skipped by authority rules are passed
        // over.
        final Optional<String> nextStageCode = this.stageRouter.nextStage(definition, instance.getCurrentStageCode(), commandSource);
        if (nextStageCode.isEmpty()) {
            // Stay IN_PROGRESS until the command succeeds. TerminalStageExecutionAspect marks the instance COMPLETED
            // only after approveEntry returns; a failed execution stays retryable for this approver.
            this.terminalStageExecution.arm(instance.getId());
            return ApprovalWorkflowDecision.PROCEED_TO_EXECUTE;
        }

        instance.setCurrentStageCode(nextStageCode.get());
        this.workflowInstanceRepository.saveAndFlush(instance);
        return ApprovalWorkflowDecision.STAGE_RECORDED;
    }

    @Override
    @Transactional
    public ApprovalWorkflowDecision processCheckerReject(final CommandSource commandSource, final AppUser checker) {
        if (!this.tenantConfiguration.isApprovalWorkflowsEnabled()) {
            return ApprovalWorkflowDecision.NOT_APPLICABLE;
        }
        if (checker.isCheckerSuperUser()) {
            return ApprovalWorkflowDecision.WORKFLOW_REJECTED;
        }

        final WorkflowInstance instance = findInProgressInstance(commandSource.getId());
        if (instance == null) {
            return ApprovalWorkflowDecision.NOT_APPLICABLE;
        }

        final WorkflowDefinition definition = instance.getWorkflowDefinition();
        definition.getTransitions().size();
        final WorkflowStage currentStage = definition.findStageByCode(instance.getCurrentStageCode())
                .orElseThrow(() -> new WorkflowRuntimeException("stage.not.found",
                        "Workflow stage " + instance.getCurrentStageCode() + " is not defined", instance.getCurrentStageCode()));

        this.stageAuthorizationService.validateActorMayRejectAtStage(commandSource, instance, checker, currentStage);
        if (this.workflowInstanceActionRepository.existsByWorkflowInstanceIdAndStageCodeAndActionAndCreatedBy(instance.getId(),
                instance.getCurrentStageCode(), WorkflowApprovalAction.REJECT, checker.getId())) {
            throw new WorkflowRuntimeException("duplicate.rejection",
                    "User has already rejected at stage " + instance.getCurrentStageCode(), instance.getCurrentStageCode());
        }
        recordAction(instance, instance.getCurrentStageCode(), WorkflowApprovalAction.REJECT, null);

        if (isStageRejected(currentStage, instance)) {
            instance.setStatus(WorkflowInstanceStatus.REJECTED);
            this.workflowInstanceRepository.saveAndFlush(instance);
            return ApprovalWorkflowDecision.WORKFLOW_REJECTED;
        }

        return ApprovalWorkflowDecision.STAGE_RECORDED;
    }

    /** Only approving is limited: whoever approved an earlier stage may still reject the request. */
    private void requireDifferentApproverPerStage(final WorkflowInstance instance, final AppUser checker) {
        if (this.tenantConfiguration.isDifferentApproverPerStageRequired()
                && this.workflowInstanceActionRepository.existsByWorkflowInstanceIdAndStageCodeNotAndActionAndCreatedBy(instance.getId(),
                        instance.getCurrentStageCode(), WorkflowApprovalAction.APPROVE, checker.getId())) {
            throw new WorkflowRuntimeException("different.approver.required",
                    "User has already approved another stage of this request, so a different user must approve stage "
                            + instance.getCurrentStageCode(),
                    instance.getCurrentStageCode());
        }
    }

    private boolean isRetryableTerminalExecution(final CommandSource commandSource, final WorkflowDefinition definition,
            final WorkflowInstance instance, final WorkflowStage currentStage) {
        if (this.stageRouter.nextStage(definition, instance.getCurrentStageCode(), commandSource).isPresent()) {
            return false;
        }
        final long approvalCount = this.workflowInstanceActionRepository.countDistinctActorsByInstanceAndStageAndAction(instance.getId(),
                instance.getCurrentStageCode(), WorkflowApprovalAction.APPROVE);
        return approvalCount >= currentStage.getRequiredApprovals();
    }

    private WorkflowInstance findInProgressInstance(final Long commandSourceId) {
        return this.workflowInstanceRepository.findByCommandSourceIdWithDefinitionGraph(commandSourceId)
                .filter(WorkflowInstance::isInProgress).orElse(null);
    }

    private void recordAction(final WorkflowInstance instance, final String stageCode, final WorkflowApprovalAction action,
            final String comment) {
        this.workflowInstanceActionRepository.saveAndFlush(WorkflowInstanceAction.create(instance, stageCode, action, comment));
    }

    private boolean isStageRejected(final WorkflowStage stage, final WorkflowInstance instance) {
        // people, not clicks: one user rejecting twice must not reach a threshold of two alone
        final long rejectionCount = this.workflowInstanceActionRepository.countDistinctActorsByInstanceAndStageAndAction(instance.getId(),
                instance.getCurrentStageCode(), WorkflowApprovalAction.REJECT);
        return switch (stage.getRejectionPolicy()) {
            case ANY -> rejectionCount >= 1;
            case ALL -> rejectionCount >= stage.getRequiredApprovals();
            case THRESHOLD -> stage.getRejectionThreshold() != null && rejectionCount >= stage.getRejectionThreshold();
        };
    }
}
