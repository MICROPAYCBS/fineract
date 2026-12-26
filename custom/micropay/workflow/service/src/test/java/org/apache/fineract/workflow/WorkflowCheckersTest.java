/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow;

import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.service.ApprovalWorkflowDecision;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepository;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.workflow.domain.WorkflowApprovalAction;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowInstance;
import org.apache.fineract.workflow.domain.WorkflowInstanceAction;
import org.apache.fineract.workflow.domain.WorkflowInstanceActionRepository;
import org.apache.fineract.workflow.domain.WorkflowInstanceRepository;
import org.apache.fineract.workflow.domain.WorkflowInstanceStatus;
import org.apache.fineract.workflow.domain.WorkflowRejectionPolicy;
import org.apache.fineract.workflow.domain.WorkflowStage;
import org.apache.fineract.workflow.exception.WorkflowRuntimeException;
import org.apache.fineract.workflow.service.TerminalStageExecution;
import org.apache.fineract.workflow.service.WorkflowInstanceProcessServiceImpl;
import org.apache.fineract.workflow.service.WorkflowStageAuthorizationService;
import org.apache.fineract.workflow.service.WorkflowStageRouter;
import org.apache.fineract.workflow.service.WorkflowTenantConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Who may approve or reject at a stage, and how many people it takes, with the recorded actions kept in memory. */
class WorkflowCheckersTest {

    private record Recorded(String stage, WorkflowApprovalAction action, long user) {
    }

    private final OfficeRepository offices = mock(OfficeRepository.class);
    private final WorkflowTenantConfiguration settings = mock(WorkflowTenantConfiguration.class);
    private final WorkflowInstanceRepository instances = mock(WorkflowInstanceRepository.class);
    private final WorkflowInstanceActionRepository actions = mock(WorkflowInstanceActionRepository.class);
    private final WorkflowStageAuthorizationService authorization = new WorkflowStageAuthorizationService(this.offices);
    private final WorkflowInstanceProcessServiceImpl service = new WorkflowInstanceProcessServiceImpl(this.settings, this.instances,
            this.actions, this.authorization, new TerminalStageExecution(this.instances), WorkflowStageRouter.withoutSkips());
    private final CommandSource request = mock(CommandSource.class);
    private final WorkflowDefinition definition = WorkflowTestFixtures.linearTwoStageDefinitionForApproveLoan();
    private final WorkflowStage stage = this.definition.findStageByCode("BRANCH_MANAGER").orElseThrow();
    private final WorkflowInstance instance = WorkflowInstance.create(42L, this.definition, "BRANCH_MANAGER");
    private final List<Recorded> recorded = new ArrayList<>();
    private long acting;

    @BeforeEach
    void setUp() {
        this.instance.setId(1L);
        when(this.settings.isApprovalWorkflowsEnabled()).thenReturn(true);
        when(this.request.getId()).thenReturn(42L);
        when(this.request.getOfficeId()).thenReturn(null);
        when(this.instances.findByCommandSourceIdWithDefinitionGraph(42L)).thenReturn(Optional.of(this.instance));
        when(this.actions.saveAndFlush(any())).thenAnswer(call -> {
            final WorkflowInstanceAction action = call.getArgument(0);
            this.recorded.add(new Recorded(action.getStageCode(), action.getAction(), this.acting));
            return action;
        });
        when(this.actions.existsByWorkflowInstanceIdAndStageCodeAndActionAndCreatedBy(anyLong(), anyString(), any(), anyLong()))
                .thenAnswer(call -> this.recorded.contains(new Recorded(call.getArgument(1), call.getArgument(2), call.getArgument(3))));
        when(this.actions.countDistinctActorsByInstanceAndStageAndAction(anyLong(), anyString(), any())).thenAnswer(call -> this.recorded
                .stream().filter(r -> r.stage().equals(call.getArgument(1)) && r.action() == call.getArgument(2)).distinct().count());
    }

    @Test
    void oneUserCannotReachARejectionThresholdAlone() {
        this.stage.setRejectionPolicy(WorkflowRejectionPolicy.THRESHOLD);
        this.stage.setRejectionThreshold(2);
        assertEquals(ApprovalWorkflowDecision.STAGE_RECORDED, reject(5));
        assertRefused("duplicate.rejection", () -> reject(5));
        assertEquals(WorkflowInstanceStatus.IN_PROGRESS, this.instance.getStatus());
        assertEquals(ApprovalWorkflowDecision.WORKFLOW_REJECTED, reject(6));
        assertEquals(WorkflowInstanceStatus.REJECTED, this.instance.getStatus());
        assertEquals(ApprovalWorkflowDecision.NOT_APPLICABLE, reject(7));
    }

    @Test
    void allMeansAsManyRejectionsAsApprovals() {
        this.stage.setRejectionPolicy(WorkflowRejectionPolicy.ALL);
        this.stage.setRequiredApprovals(2);
        assertEquals(ApprovalWorkflowDecision.STAGE_RECORDED, reject(5));
        assertEquals(ApprovalWorkflowDecision.WORKFLOW_REJECTED, reject(6));
        this.instance.setStatus(WorkflowInstanceStatus.IN_PROGRESS);
        this.stage.setRejectionPolicy(WorkflowRejectionPolicy.THRESHOLD);
        assertEquals(ApprovalWorkflowDecision.STAGE_RECORDED, reject(7), "a threshold that was never set is never met");
    }

    @Test
    void approvalsMoveTheRequestOnlyWhenThereAreEnough() {
        this.stage.setRequiredApprovals(2);
        assertEquals(ApprovalWorkflowDecision.STAGE_RECORDED, approve(5));
        assertRefused("duplicate.approval", () -> approve(5));
        assertEquals("BRANCH_MANAGER", this.instance.getCurrentStageCode());
        assertEquals(ApprovalWorkflowDecision.STAGE_RECORDED, approve(6));
        assertEquals("HEAD_OFFICE", this.instance.getCurrentStageCode());
        this.definition.findStageByCode("HEAD_OFFICE").orElseThrow().setRequiredApprovals(2);
        assertEquals(ApprovalWorkflowDecision.STAGE_RECORDED, approve(5));
        assertRefused("duplicate.approval", () -> approve(5));
        assertEquals(ApprovalWorkflowDecision.PROCEED_TO_EXECUTE, approve(6));
        assertEquals(ApprovalWorkflowDecision.PROCEED_TO_EXECUTE, approve(6), "a failed execution can be tried again");
    }

    @Test
    void aStageThatNoLongerExistsIsNamed() {
        this.instance.setCurrentStageCode("GONE");
        assertRefused("stage.not.found", () -> approve(5));
        assertRefused("stage.not.found", () -> reject(5));
    }

    @Test
    void withoutAWorkflowNothingIsDecidedHere() {
        final AppUser superUser = user(5, 1L, ".");
        when(superUser.isCheckerSuperUser()).thenReturn(true);
        assertEquals(ApprovalWorkflowDecision.PROCEED_TO_EXECUTE, this.service.processCheckerApprove(this.request, superUser));
        assertEquals(ApprovalWorkflowDecision.WORKFLOW_REJECTED, this.service.processCheckerReject(this.request, superUser));
        when(this.settings.isApprovalWorkflowsEnabled()).thenReturn(false);
        assertEquals(ApprovalWorkflowDecision.NOT_APPLICABLE, approve(5));
        assertEquals(ApprovalWorkflowDecision.NOT_APPLICABLE, reject(5));
    }

    @Test
    void anActionMustBeEnabledAtTheStage() {
        this.stage.getActions().removeIf(action -> action.getAction() == WorkflowApprovalAction.REJECT);
        assertRefused("action.not.enabled", () -> reject(5));
        assertEquals(ApprovalWorkflowDecision.STAGE_RECORDED, approve(5));
    }

    @Test
    void aBranchActsOnItsOwnAndLowerBranches() {
        when(this.request.getOfficeId()).thenReturn(3L);
        final Office office = mock(Office.class);
        when(office.getHierarchy()).thenReturn(".2.3.");
        assertRefused("approver.not.authorized", () -> check(user(5, 2L, ".2.")));
        when(this.offices.findById(3L)).thenReturn(Optional.of(office));
        assertDoesNotThrow(() -> check(user(5, 2L, ".2.")));
        assertDoesNotThrow(() -> check(user(5, 3L, ".2.3.")));
        assertRefused("approver.not.authorized", () -> check(user(5, 4L, ".4.")));
        assertRefused("approver.not.authorized", () -> check(user(5, 4L, null)));
        assertFalse(eligible(user(5, 4L, ".4.")));
        this.stage.setAllowCrossBranchAccess(true);
        assertDoesNotThrow(() -> check(user(5, 4L, ".4.")));
        assertTrue(eligible(user(5, 4L, ".4.")));
        this.stage.setAllowCrossBranchAccess(false);
        when(office.getHierarchy()).thenReturn(null);
        assertRefused("approver.not.authorized", () -> check(user(5, 2L, ".2.")));
    }

    @Test
    void theMakerDoesNotApproveTheirOwnRequest() {
        final AppUser maker = user(5, 1L, ".");
        when(this.request.getMaker()).thenReturn(maker);
        this.stage.setRequireDistinctApprover(true);
        assertRefused("same.approver.as.maker", () -> check(maker));
        assertDoesNotThrow(() -> check(user(6, 1L, ".")));
        this.stage.setRequireDistinctApprover(false);
        assertDoesNotThrow(() -> check(maker));
    }

    @Test
    void theCheckerPermissionAndTheRoleAreBothNeeded() {
        final AppUser checker = user(5, 1L, ".");
        when(checker.hasAnyPermission("APPROVE_LOAN_CHECKER")).thenReturn(false);
        assertRefused("approver.not.authorized", () -> check(checker));
        assertFalse(eligible(checker));
        when(checker.hasAnyPermission("APPROVE_LOAN_CHECKER")).thenReturn(true);
        assertTrue(eligible(checker));
        final Role role = new Role("Manager", "Managers");
        role.setId(3L);
        this.stage.setRole(role);
        when(checker.getRoles()).thenReturn(null);
        assertFalse(eligible(checker));
        when(checker.getRoles()).thenReturn(Set.of(role));
        assertTrue(eligible(checker));
    }

    private void check(final AppUser user) {
        this.authorization.validateActorMayApproveAtStage(this.request, this.instance, user, this.stage);
    }

    private boolean eligible(final AppUser user) {
        return this.authorization.isEligibleParticipant(user, this.request, this.instance, this.stage);
    }

    private ApprovalWorkflowDecision approve(final long user) {
        this.acting = user;
        return this.service.processCheckerApprove(this.request, user(user, 1L, "."));
    }

    private ApprovalWorkflowDecision reject(final long user) {
        this.acting = user;
        return this.service.processCheckerReject(this.request, user(user, 1L, "."));
    }

    private static AppUser user(final long id, final Long officeId, final String hierarchy) {
        final Office office = mock(Office.class);
        when(office.getId()).thenReturn(officeId);
        when(office.getHierarchy()).thenReturn(hierarchy);
        final AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(id);
        when(user.getOffice()).thenReturn(office);
        when(user.hasAnyPermission(anyString())).thenReturn(true);
        return user;
    }

    private static void assertRefused(final String code, final org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        final WorkflowRuntimeException refused = catchThrowableOfType(WorkflowRuntimeException.class, call);
        assertNotNull(refused, code);
        assertEquals("error.msg.workflow.instance." + code, refused.getGlobalisationMessageCode());
    }
}
