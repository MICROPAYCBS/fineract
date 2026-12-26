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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.workflow.api.WorkflowDefinitionApiResource;
import org.apache.fineract.workflow.api.WorkflowInstanceApiResource;
import org.apache.fineract.workflow.data.WorkflowDefinitionData;
import org.apache.fineract.workflow.data.WorkflowStageData;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.apache.fineract.workflow.domain.WorkflowDefinitionRepository;
import org.apache.fineract.workflow.domain.WorkflowDefinitionStatus;
import org.apache.fineract.workflow.domain.WorkflowInstance;
import org.apache.fineract.workflow.domain.WorkflowInstanceRepository;
import org.apache.fineract.workflow.domain.WorkflowPermissionRepository;
import org.apache.fineract.workflow.domain.WorkflowRejectionPolicy;
import org.apache.fineract.workflow.domain.WorkflowRoleRepository;
import org.apache.fineract.workflow.domain.WorkflowStage;
import org.apache.fineract.workflow.exception.WorkflowConfigurationException;
import org.apache.fineract.workflow.exception.WorkflowDefinitionNotFoundException;
import org.apache.fineract.workflow.exception.WorkflowDefinitionStateException;
import org.apache.fineract.workflow.exception.WorkflowInstanceNotFoundException;
import org.apache.fineract.workflow.serialization.WorkflowDefinitionDataValidator;
import org.apache.fineract.workflow.service.WorkflowDefinitionAssembler;
import org.apache.fineract.workflow.service.WorkflowDefinitionReadPlatformServiceImpl;
import org.apache.fineract.workflow.service.WorkflowDefinitionStructureValidator;
import org.apache.fineract.workflow.service.WorkflowDefinitionWritePlatformServiceImpl;
import org.apache.fineract.workflow.service.WorkflowInstanceReadPlatformServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

/** Workflow definitions from the request to the stored stages and back, with only the repositories faked. */
class WorkflowDefinitionsTest {

    private static final String TASK = "CREATE_CLIENT";

    private final WorkflowDefinitionRepository definitions = mock(WorkflowDefinitionRepository.class);
    private final WorkflowInstanceRepository instances = mock(WorkflowInstanceRepository.class);
    private final WorkflowPermissionRepository permissions = mock(WorkflowPermissionRepository.class);
    private final WorkflowRoleRepository roles = mock(WorkflowRoleRepository.class);
    private final Permission permission = mock(Permission.class);
    private final Role manager = new Role("Manager", "Managers");
    private final WorkflowDefinitionStructureValidator structure = new WorkflowDefinitionStructureValidator();
    private final WorkflowDefinitionWritePlatformServiceImpl writes = new WorkflowDefinitionWritePlatformServiceImpl(this.definitions,
            this.instances, this.permissions, new WorkflowDefinitionDataValidator(new FromJsonHelper()),
            new WorkflowDefinitionAssembler(this.roles), this.structure);
    private final WorkflowDefinitionReadPlatformServiceImpl reads = new WorkflowDefinitionReadPlatformServiceImpl(this.definitions);

    @BeforeEach
    void setUp() {
        this.manager.setId(3L);
        when(this.permissions.findOneByCode(TASK)).thenReturn(Optional.of(this.permission));
        when(this.roles.findById(3L)).thenReturn(Optional.of(this.manager));
        when(this.definitions.saveAndFlush(any())).thenAnswer(call -> {
            final WorkflowDefinition saved = call.getArgument(0);
            saved.setId(7L);
            when(this.definitions.findById(7L)).thenReturn(Optional.of(saved));
            return saved;
        });
    }

    @Test
    void aDefinitionIsStoredAsAskedAndReadBack() {
        assertEquals(7L, this.writes.create(command("""
                {'taskPermissionCode':'CREATE_CLIENT','name':'New clients','description':'Two steps','priority':4,
                 'stages':[{'stageCode':'REVIEW','name':'Review','stageType':'review','requiredApprovals':2,'rejectionPolicy':'threshold',
                   'rejectionThreshold':2,'expiryPeriodUnit':'days','expiryPeriodValue':3,'escalationEnabled':true,
                   'escalationTargetStageCode':'FINAL','allowCrossBranchAccess':true,'requireDistinctApprover':false,'roleId':3,
                   'actions':['APPROVE','approve','REJECT']},
                  {'stageCode':'FINAL','stageType':'APPROVAL','requiredApprovals':1,'actions':['APPROVE']}],
                 'transitions':[{'fromStageCode':'REVIEW','toStageCode':'FINAL','sequenceNo':1}]}""")).getResourceId());

        final WorkflowDefinitionData read = this.reads.retrieveOne(7L);
        assertThat(read).extracting("taskPermissionCode", "name", "description", "status", "priority").containsExactly(TASK, "New clients",
                "Two steps", "DRAFT", 4);
        final WorkflowStageData review = read.getStages().get(0);
        assertThat(review)
                .extracting("stageType", "requiredApprovals", "rejectionPolicy", "rejectionThreshold", "expiryPeriodUnit",
                        "expiryPeriodValue", "escalationEnabled", "escalationTargetStageCode", "allowCrossBranchAccess",
                        "requireDistinctApprover", "roleId", "roleName")
                .containsExactly("REVIEW", 2, "THRESHOLD", 2, "DAYS", 3, true, "FINAL", true, false, 3L, "Manager");
        assertThat(review.getActions()).as("an action named twice counts once").containsExactly("APPROVE", "REJECT");
        assertThat(read.getStages().get(1))
                .extracting("rejectionPolicy", "expiryPeriodUnit", "escalationEnabled", "requireDistinctApprover", "roleId", "roleName")
                .containsExactly("ANY", null, false, true, null, null);
        assertThat(read.getTransitions()).hasSize(1).first().extracting("fromStageCode", "toStageCode", "sequenceNo")
                .containsExactly("REVIEW", "FINAL", 1);
    }

    @Test
    void theOldStagesAreRemovedBeforeTheNewOnesAreWritten() {
        this.writes.create(command(json("")));
        final WorkflowDefinition stored = this.definitions.findById(7L).orElseThrow();
        final List<Integer> stagesAtFlush = new java.util.ArrayList<>();
        org.mockito.Mockito.doAnswer(call -> stagesAtFlush.add(stored.getStages().size())).when(this.definitions).flush();
        this.writes.update(7L, command(json(",'description':'new'")));
        assertThat(stagesAtFlush).containsExactly(0);
        assertThat(stored.getStages()).extracting(WorkflowStage::getStageCode).containsExactly("A");
        assertEquals("new", stored.getDescription());
        assertEquals(0, stored.getPriority());
        final InOrder order = inOrder(this.definitions);
        order.verify(this.definitions).flush();
        order.verify(this.definitions).saveAndFlush(stored);
    }

    @Test
    void aNameIsUsedOncePerTask() {
        when(this.definitions.existsByTaskPermissionCodeAndNameIgnoreCase(TASK, "W")).thenReturn(true);
        assertRefused("duplicate.name", () -> this.writes.create(command(json(""))));
        when(this.definitions.findById(7L)).thenReturn(Optional.of(WorkflowDefinition.create(TASK, "Other", null, 0)));
        when(this.definitions.existsByTaskPermissionCodeAndNameIgnoreCaseAndIdNot(TASK, "W", 7L)).thenReturn(true);
        assertRefused("duplicate.name", () -> this.writes.update(7L, command(json(""))));
        verify(this.definitions, never()).flush();
    }

    @Test
    void whatTheRequestMustHold() {
        assertThrows(InvalidJsonException.class, () -> this.writes.create(command(" ")));
        assertThat(faults("{}")).containsExactlyInAnyOrder("taskPermissionCode", "name");
        assertThat(faults(json(",'priority':-1,'description':'" + "x".repeat(1001) + "'"))).containsExactlyInAnyOrder("priority",
                "description");
        assertThat(faults("{'taskPermissionCode':'CREATE_CLIENT','name':'W','stages':[null," + stage("A") + "," + stage("A")
                + ",{}],'transitions':[null,{}]}")).containsExactlyInAnyOrder("stages[0]", "stages[2].stageCode", "stages[3].stageCode",
                        "stages[3].stageType", "stages[3].requiredApprovals", "transitions[0]", "transitions[1].fromStageCode",
                        "transitions[1].toStageCode", "transitions[1].sequenceNo");
        assertThat(
                faults("{'taskPermissionCode':'CREATE_CLIENT','name':'W','stages':[{'stageCode':'A','stageType':'X','requiredApprovals':0,"
                        + "'rejectionPolicy':'X','rejectionThreshold':0,'expiryPeriodUnit':'X','expiryPeriodValue':0,'roleId':0,'actions':['X'],"
                        + "'name':'" + "x".repeat(256) + "','escalationTargetStageCode':'" + "x".repeat(101) + "'}]}"))
                .hasSize(10);
    }

    @Test
    void whatTheRequestNamesMustExist() {
        assertRefused("unknown.task", () -> this.writes.create(command("{'taskPermissionCode':'NOPE','name':'W'}")));
        assertRefused("transition.unknown.stage", () -> this.writes.create(command(transition("X", "A"))));
        assertRefused("transition.unknown.stage", () -> this.writes.create(command(transition("A", "X"))));
        assertRefused("unknown.role", () -> this.writes.create(command(withRole(9))));
        this.manager.disableRole();
        assertRefused("role.disabled", () -> this.writes.create(command(withRole(3))));
    }

    @Test
    void onlyADraftIsDeletedAndOnlyAMakerCheckerTaskActivated() {
        this.writes.create(command(json("")));
        final WorkflowDefinition stored = this.definitions.findById(7L).orElseThrow();
        assertRefused("task.not.maker.checker.enabled", () -> this.writes.activate(7L));
        when(this.permission.hasMakerCheckerEnabled()).thenReturn(true);
        this.writes.activate(7L);
        assertTrue(stored.isActive());
        assertThrows(WorkflowDefinitionStateException.class, () -> this.writes.activate(7L));
        assertThrows(WorkflowDefinitionStateException.class, () -> this.writes.delete(7L));
        this.writes.deactivate(7L);
        assertEquals(WorkflowDefinitionStatus.INACTIVE, stored.getStatus());
        stored.setStatus(WorkflowDefinitionStatus.DRAFT);
        this.writes.delete(7L);
        verify(this.definitions).delete(stored);
        assertThrows(WorkflowDefinitionNotFoundException.class, () -> this.writes.delete(8L));
        assertThrows(WorkflowDefinitionNotFoundException.class, () -> this.reads.retrieveOne(8L));
    }

    @Test
    void aStageMustMakeSenseBeforeActivation() {
        assertStage("role.disabled", stage -> {
            this.manager.disableRole();
            stage.setRole(this.manager);
        });
        assertStage("stage.without.actions", stage -> stage.getActions().clear());
        assertStage("stage.without.approve.action", stage -> stage.getActions().remove(0));
        assertStage("rejection.threshold.missing", stage -> stage.setRejectionPolicy(WorkflowRejectionPolicy.THRESHOLD));
        assertStage("rejection.threshold.not.applicable", stage -> stage.setRejectionThreshold(2));
    }

    @Test
    void theListIsFilteredByTaskAndStatus() {
        final WorkflowDefinition one = WorkflowDefinition.create(TASK, "One", null, 0);
        when(this.definitions.findAll()).thenReturn(List.of(one, one, one, one));
        when(this.definitions.findByTaskPermissionCode(TASK)).thenReturn(List.of(one, one, one));
        when(this.definitions.findByStatus(WorkflowDefinitionStatus.DRAFT)).thenReturn(List.of(one, one));
        when(this.definitions.findByTaskPermissionCodeAndStatus(TASK, WorkflowDefinitionStatus.DRAFT)).thenReturn(List.of(one));
        assertThat(this.reads.retrieveAll(null, " ")).hasSize(4);
        assertThat(this.reads.retrieveAll(TASK, null)).hasSize(3);
        assertThat(this.reads.retrieveAll("", "draft")).hasSize(2);
        assertThat(this.reads.retrieveAll(TASK, "DRAFT")).hasSize(1);
        assertThrows(UnrecognizedQueryParamException.class, () -> this.reads.retrieveAll(null, "bogus"));
    }

    @Test
    void everyRequestBecomesItsCommand() {
        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        final AppUser user = mock(AppUser.class);
        when(context.authenticatedUser()).thenReturn(user);
        final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
        final WorkflowDefinitionApiResource api = new WorkflowDefinitionApiResource(context, this.reads, commands);
        api.create("{}");
        api.update(7L, "{}");
        api.stateTransition(7L, "Activate");
        api.stateTransition(7L, "deactivate");
        api.delete(7L);
        assertThrows(UnrecognizedQueryParamException.class, () -> api.stateTransition(7L, null));
        final ArgumentCaptor<CommandWrapper> sent = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(commands, org.mockito.Mockito.times(5)).logCommandSource(sent.capture());
        assertThat(sent.getAllValues()).extracting(CommandWrapper::actionName).containsExactly("CREATE", "UPDATE", "ACTIVATE", "DEACTIVATE",
                "DELETE");
        assertThat(sent.getAllValues()).extracting(CommandWrapper::entityName).containsOnly("WORKFLOW_DEFINITION");

        assertThat(api.retrieveAll(null, null)).isEmpty();
        assertThrows(WorkflowDefinitionNotFoundException.class, () -> api.retrieveOne(8L));
        verify(user, org.mockito.Mockito.times(2)).validateHasReadPermission("WORKFLOW_DEFINITION");

        final WorkflowInstanceApiResource held = new WorkflowInstanceApiResource(context,
                new WorkflowInstanceReadPlatformServiceImpl(this.instances));
        assertThrows(WorkflowInstanceNotFoundException.class, () -> held.retrieveByCommandSourceId(5L));
        when(this.instances.findByCommandSourceId(5L))
                .thenReturn(Optional.of(WorkflowInstance.create(5L, WorkflowDefinition.create(TASK, "One", null, 0), "A")));
        assertThat(held.retrieveByCommandSourceId(5L)).extracting("commandSourceId", "taskPermissionCode", "currentStageCode", "status")
                .containsExactly(5L, TASK, "A", "IN_PROGRESS");
    }

    private void assertStage(final String code, final java.util.function.Consumer<WorkflowStage> change) {
        final WorkflowDefinition definition = WorkflowDefinition.create(TASK, "W", null, 0);
        final WorkflowStage stage = WorkflowTestFixtures.stage("A");
        change.accept(stage);
        definition.addStage(stage);
        assertRefused(code, () -> this.structure.validateForActivation(definition));
    }

    private static void assertRefused(final String code, final org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        final WorkflowConfigurationException refused = catchThrowableOfType(WorkflowConfigurationException.class, call);
        assertThat(refused).as(code).isNotNull();
        assertEquals("error.msg.workflow.configuration." + code, refused.getGlobalisationMessageCode());
    }

    private List<String> faults(final String json) {
        return assertThrows(PlatformApiDataValidationException.class, () -> this.writes.create(command(json))).getErrors().stream()
                .map(ApiParameterError::getParameterName).distinct().toList();
    }

    private static String stage(final String code) {
        return "{'stageCode':'" + code + "','stageType':'APPROVAL','requiredApprovals':1,'actions':['APPROVE','REJECT']}";
    }

    private static String json(final String more) {
        return "{'taskPermissionCode':'CREATE_CLIENT','name':'W','stages':[" + stage("A") + "]" + more + "}";
    }

    private static String transition(final String from, final String to) {
        return json(",'transitions':[{'fromStageCode':'" + from + "','toStageCode':'" + to + "','sequenceNo':1}]");
    }

    private static String withRole(final int role) {
        return json("").replace("'requiredApprovals':1", "'requiredApprovals':1,'roleId':" + role);
    }

    private static JsonCommand command(final String json) {
        return JsonCommand.fromExistingCommand(1L, json, JsonParser.parseString(json), new FromJsonHelper(), null, null, null, null, null,
                null, null, null, null);
    }
}
