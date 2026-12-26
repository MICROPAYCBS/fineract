/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonSyntaxException;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.apache.fineract.commands.annotation.CommandType;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.scoring.ScoringDatabase;
import org.apache.fineract.scoring.domain.ScoringDecision;
import org.apache.fineract.scoring.domain.ScoringMode;
import org.apache.fineract.scoring.domain.ScoringProductConfig;
import org.apache.fineract.scoring.domain.ScoringTrigger;
import org.apache.fineract.scoring.exception.ScoringConfigurationException;
import org.apache.fineract.scoring.handler.ActivateScorecardCommandHandler;
import org.apache.fineract.scoring.handler.CreateScorecardCommandHandler;
import org.apache.fineract.scoring.handler.CreateScoringAuthorityRuleCommandHandler;
import org.apache.fineract.scoring.handler.CreateScoringLimitPolicyCommandHandler;
import org.apache.fineract.scoring.handler.DeleteScoringAuthorityRuleCommandHandler;
import org.apache.fineract.scoring.handler.OverrideScoringDecisionCommandHandler;
import org.apache.fineract.scoring.handler.RetireScorecardCommandHandler;
import org.apache.fineract.scoring.handler.ScoreLoanCommandHandler;
import org.apache.fineract.scoring.handler.UpdateScorecardCommandHandler;
import org.apache.fineract.scoring.handler.UpdateScoringAuthorityRuleCommandHandler;
import org.apache.fineract.scoring.handler.UpdateScoringLimitPolicyCommandHandler;
import org.apache.fineract.scoring.handler.UpdateScoringProductConfigCommandHandler;
import org.apache.fineract.scoring.input.ScoringInputCollector;
import org.apache.fineract.scoring.input.ScoringInputCollector.LoanFacts;
import org.apache.fineract.scoring.service.ScorecardWritePlatformService;
import org.apache.fineract.scoring.service.ScoringAccess;
import org.apache.fineract.scoring.service.ScoringAuthorityReadPlatformService;
import org.apache.fineract.scoring.service.ScoringAuthorityWritePlatformService;
import org.apache.fineract.scoring.service.ScoringLimitPlatformService;
import org.apache.fineract.scoring.service.ScoringReadPlatformService;
import org.apache.fineract.scoring.service.ScoringService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Each request reads with its permission or becomes the right command, and each command reaches its service. */
class ScoringApiTest {

    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final AppUser user = mock(AppUser.class);
    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private final ScoringReadPlatformService reads = mock(ScoringReadPlatformService.class);
    private final ScoringAuthorityReadPlatformService authorityReads = mock(ScoringAuthorityReadPlatformService.class);
    private final ScoringLimitPlatformService limits = mock(ScoringLimitPlatformService.class);
    private final ScoringService scoring = mock(ScoringService.class);
    private final ScoringApiResource api = new ScoringApiResource(this.context, this.reads, this.authorityReads, this.limits,
            this.commands);
    private final ScoringScorecardApiResource cards = new ScoringScorecardApiResource(this.context, this.reads, this.scoring, this.commands,
            new FromJsonHelper());
    private final ScoringAuthorityRuleApiResource rules = new ScoringAuthorityRuleApiResource(this.context, this.authorityReads,
            this.commands);
    private final ScoringLimitPolicyApiResource policies = new ScoringLimitPolicyApiResource(this.context, this.limits, this.commands);

    @BeforeEach
    void setUp() {
        when(this.context.authenticatedUser()).thenReturn(this.user);
    }

    @Test
    void readsNeedTheirPermission() {
        final List<Supplier<Object>> requests = List.of(this.api::retrieveCharacteristics, () -> this.api.retrieveProductConfig(1L),
                () -> this.api.retrieveDecisions(1L, null), () -> this.api.retrieveApprovalRoute(1L, null),
                () -> this.api.retrieveClientLimits(1L), () -> this.cards.retrieveAll(null, null), () -> this.cards.retrieveOne(1L),
                () -> this.cards.stateTransitionOrTest(1L, "test", "{\"loanId\":8}"), () -> this.rules.retrieveRules(null),
                () -> this.rules.retrieveRule(1L), this.policies::retrievePolicies, () -> this.policies.retrievePolicy(1L));
        requests.forEach(Supplier::get);
        verify(this.scoring).test(1L, 8L);
        verify(this.reads).retrieveDecisions(1L, null);
        verify(this.limits).retrieveClientLimits(1L);
        verify(this.user).validateHasReadPermission("SCORING_DECISION");
        verify(this.user).validateHasReadPermission("SCORING_LIMIT");
        verify(this.user).validateHasReadPermission("SCORING_PRODUCT_CONFIG");

        ScoringDatabase.refuse(this.context, this.user);
        for (Supplier<Object> request : requests) {
            assertThrows(NoAuthorizationException.class, request::get);
        }
        verifyNoInteractions(this.commands);
    }

    @Test
    void changesBecomeCommands() {
        sent(() -> this.api.updateProductConfig(5L, "{}"), "UPDATE", "SCORING_PRODUCT_CONFIG", "/scoring/products/5");
        sent(() -> this.api.overrideDecision(5L, "Override", "{}"), "OVERRIDE", "SCORING_DECISION",
                "/scoring/decisions/5?command=override");
        assertEquals(8L, sent(() -> this.api.scoreLoan(8L, "score"), "SCORE", "LOAN", "/scoring/loans/8?command=score").getLoanId());
        sent(() -> this.cards.create("{}"), "CREATE", "SCORECARD", "/scoring/scorecards");
        sent(() -> this.cards.update(5L, "{}"), "UPDATE", "SCORECARD", "/scoring/scorecards/5");
        sent(() -> this.cards.stateTransitionOrTest(5L, "activate", null), "ACTIVATE", "SCORECARD",
                "/scoring/scorecards/5?command=activate");
        sent(() -> this.cards.stateTransitionOrTest(5L, "retire", null), "RETIRE", "SCORECARD", "/scoring/scorecards/5?command=retire");
        sent(() -> this.rules.createRule("{}"), "CREATE", "SCORING_AUTHORITY_RULE", "/scoring/authority-rules");
        sent(() -> this.rules.updateRule(5L, "{}"), "UPDATE", "SCORING_AUTHORITY_RULE", "/scoring/authority-rules/5");
        sent(() -> this.rules.deleteRule(5L), "DELETE", "SCORING_AUTHORITY_RULE", "/scoring/authority-rules/5");
        sent(() -> this.policies.createPolicy("{}"), "CREATE", "SCORING_LIMIT_POLICY", "/scoring/limit-policies");
        sent(() -> this.policies.updatePolicy(5L, "{}"), "UPDATE", "SCORING_LIMIT_POLICY", "/scoring/limit-policies/5");
    }

    @Test
    void anUnknownCommandOrEmptyTrialIsRefused() {
        assertThrows(UnrecognizedQueryParamException.class, () -> this.api.scoreLoan(1L, "x"));
        assertThrows(UnrecognizedQueryParamException.class, () -> this.api.overrideDecision(1L, null, "{}"));
        assertThrows(UnrecognizedQueryParamException.class, () -> this.cards.stateTransitionOrTest(1L, "x", "{}"));
        for (String body : new String[] { null, " ", "{}" }) {
            assertThrows(InvalidJsonException.class, () -> this.cards.stateTransitionOrTest(1L, "test", body));
        }
        assertThrows(JsonSyntaxException.class, () -> this.cards.stateTransitionOrTest(1L, "test", "{\"loanId\":\"x\"}"));
        verifyNoInteractions(this.commands, this.scoring);
    }

    @Test
    void commandsReachTheirService() {
        final ScorecardWritePlatformService card = mock(ScorecardWritePlatformService.class);
        final ScoringAuthorityWritePlatformService authority = mock(ScoringAuthorityWritePlatformService.class);
        final JsonCommand command = mock(JsonCommand.class);
        when(command.entityId()).thenReturn(5L);
        when(command.getProductId()).thenReturn(6L);
        final CommandProcessingResult done = CommandProcessingResult.empty();
        when(card.create(command)).thenReturn(done);
        when(card.update(5L, command)).thenReturn(done);
        when(card.activate(5L)).thenReturn(done);
        when(card.retire(5L)).thenReturn(done);
        when(card.updateProductConfig(any(), any())).thenReturn(done);
        when(authority.createRule(command)).thenReturn(done);
        when(authority.updateRule(5L, command)).thenReturn(done);
        when(authority.deleteRule(5L, command)).thenReturn(done);
        when(authority.overrideDecision(5L, command)).thenReturn(done);
        when(this.limits.createPolicy(command)).thenReturn(done);
        when(this.limits.updatePolicy(5L, command)).thenReturn(done);
        for (NewCommandSourceHandler handler : List.of(new CreateScorecardCommandHandler(card), new UpdateScorecardCommandHandler(card),
                new ActivateScorecardCommandHandler(card), new RetireScorecardCommandHandler(card),
                new UpdateScoringProductConfigCommandHandler(card), new CreateScoringAuthorityRuleCommandHandler(authority),
                new UpdateScoringAuthorityRuleCommandHandler(authority), new DeleteScoringAuthorityRuleCommandHandler(authority),
                new OverrideScoringDecisionCommandHandler(authority), new CreateScoringLimitPolicyCommandHandler(this.limits),
                new UpdateScoringLimitPolicyCommandHandler(this.limits))) {
            assertSame(done, handler.processCommand(command), handler.getClass().getSimpleName());
        }
    }

    @Test
    void scoringALoanOnRequest() {
        final ScoringInputCollector inputs = mock(ScoringInputCollector.class);
        final ScoringAccess access = mock(ScoringAccess.class);
        final ScoreLoanCommandHandler handler = new ScoreLoanCommandHandler(this.scoring, inputs, access);
        assertEquals("SCORE", ScoreLoanCommandHandler.class.getAnnotation(CommandType.class).action());
        final JsonCommand command = mock(JsonCommand.class);
        when(command.getLoanId()).thenReturn(8L);
        assertThrows(ScoringConfigurationException.class, () -> handler.processCommand(command), "no such loan");
        final LoanFacts loan = new LoanFacts(8L, 20L, 5L, null, null);
        when(inputs.loanFacts(8L)).thenReturn(loan);
        assertThrows(ScoringConfigurationException.class, () -> handler.processCommand(command), "scoring is off");
        final ScoringProductConfig config = ScoringProductConfig.create(5L, "AGENT", ScoringMode.ADVISORY);
        final ScoringDecision decision = new ScoringDecision();
        decision.setId(3L);
        when(this.scoring.findActiveConfig(5L)).thenReturn(Optional.of(config));
        when(this.scoring.scoreAndRecord(loan, config, ScoringTrigger.MANUAL)).thenReturn(decision);
        assertEquals(3L, handler.processCommand(command).getResourceId());
        org.mockito.Mockito.doThrow(new NoAuthorizationException("other branch")).when(access).requireOwnLoan(8L);
        assertThrows(NoAuthorizationException.class, () -> handler.processCommand(command));
    }

    private CommandWrapper sent(final Runnable request, final String action, final String entity, final String href) {
        org.mockito.Mockito.clearInvocations(this.commands);
        request.run();
        final ArgumentCaptor<CommandWrapper> sent = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(this.commands).logCommandSource(sent.capture());
        assertEquals(action, sent.getValue().actionName());
        assertEquals(entity, sent.getValue().entityName());
        assertEquals(href, sent.getValue().getHref());
        return sent.getValue();
    }
}
