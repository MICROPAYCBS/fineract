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

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.workflow.WorkflowTestFixtures;
import org.apache.fineract.workflow.domain.WorkflowDefinition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorkflowStageRouterTest {

    private WorkflowDefinition definition;
    private CommandSource commandSource;

    @BeforeEach
    void setUp() {
        definition = WorkflowTestFixtures.definition("APPROVE_LOAN", "Loan approval", 0);
        for (final String code : List.of("CREDIT_OFFICER", "BRANCH_MANAGER", "HEAD_OF_CREDIT", "CREDIT_COMMITTEE")) {
            definition.addStage(WorkflowTestFixtures.stage(code));
        }
        // added out of order on purpose: the chain follows transitions, not insertion order
        WorkflowTestFixtures.connect(definition, "HEAD_OF_CREDIT", "CREDIT_COMMITTEE", 1);
        WorkflowTestFixtures.connect(definition, "CREDIT_OFFICER", "BRANCH_MANAGER", 1);
        WorkflowTestFixtures.connect(definition, "BRANCH_MANAGER", "HEAD_OF_CREDIT", 1);
        commandSource = CommandSource.builder().actionName("APPROVE").entityName("LOAN").loanId(5L).build();
        commandSource.setId(42L);
    }

    @Test
    void withoutApplicabilityEveryStageApplies() {
        final WorkflowStageRouter router = WorkflowStageRouter.withoutSkips();

        assertEquals(List.of("CREDIT_OFFICER", "BRANCH_MANAGER", "HEAD_OF_CREDIT", "CREDIT_COMMITTEE"), router.chain(definition));
        assertEquals(Optional.of("CREDIT_OFFICER"), router.firstStage(definition, commandSource));
        assertEquals(Optional.of("BRANCH_MANAGER"), router.nextStage(definition, "CREDIT_OFFICER", commandSource));
        assertEquals(Optional.empty(), router.nextStage(definition, "CREDIT_COMMITTEE", commandSource));
    }

    @Test
    void skippedStagesArePassedOver() {
        final WorkflowStageRouter router = router((source, def) -> Set.of("BRANCH_MANAGER", "HEAD_OF_CREDIT"));

        assertEquals(Optional.of("CREDIT_COMMITTEE"), router.nextStage(definition, "CREDIT_OFFICER", commandSource));
    }

    @Test
    void skippedEntryStageStartsAtFirstStageThatApplies() {
        final WorkflowStageRouter router = router((source, def) -> Set.of("CREDIT_OFFICER"));

        assertEquals(Optional.of("BRANCH_MANAGER"), router.firstStage(definition, commandSource));
    }

    @Test
    void lastStageThatAppliesIsTerminal() {
        final WorkflowStageRouter router = router((source, def) -> Set.of("HEAD_OF_CREDIT", "CREDIT_COMMITTEE"));

        assertEquals(Optional.empty(), router.nextStage(definition, "BRANCH_MANAGER", commandSource));
    }

    @Test
    void entryStageIsKeptWhenEveryStageIsSkipped() {
        final WorkflowStageRouter router = router(
                (source, def) -> Set.of("CREDIT_OFFICER", "BRANCH_MANAGER", "HEAD_OF_CREDIT", "CREDIT_COMMITTEE"));

        assertEquals(Optional.of("CREDIT_OFFICER"), router.firstStage(definition, commandSource));
        assertEquals(Optional.empty(), router.nextStage(definition, "CREDIT_OFFICER", commandSource));
    }

    @Test
    void skipsFromSeveralApplicabilitiesAreCombined() {
        final WorkflowStageRouter router = new WorkflowStageRouter(
                () -> List.of((source, def) -> Set.of("BRANCH_MANAGER"), (source, def) -> Set.of("HEAD_OF_CREDIT")));

        assertEquals(Optional.of("CREDIT_COMMITTEE"), router.nextStage(definition, "CREDIT_OFFICER", commandSource));
    }

    @Test
    void failingApplicabilityKeepsEveryStage() {
        final WorkflowStageRouter router = new WorkflowStageRouter(
                () -> List.of((source, def) -> Set.of("BRANCH_MANAGER"), (source, def) -> {
                    throw new IllegalStateException("authority rules unavailable");
                }));

        assertEquals(Optional.of("BRANCH_MANAGER"), router.nextStage(definition, "CREDIT_OFFICER", commandSource));
    }

    private static WorkflowStageRouter router(final WorkflowStageApplicability applicability) {
        return new WorkflowStageRouter(() -> List.of(applicability));
    }
}
