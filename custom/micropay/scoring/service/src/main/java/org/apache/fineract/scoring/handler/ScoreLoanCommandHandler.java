/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.handler;

import static org.apache.fineract.scoring.api.ScoringApiConstants.MODULE_ENABLED_PROPERTY;

import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.annotation.CommandType;
import org.apache.fineract.commands.handler.NewCommandSourceHandler;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.scoring.domain.ScoringDecision;
import org.apache.fineract.scoring.domain.ScoringProductConfig;
import org.apache.fineract.scoring.domain.ScoringTrigger;
import org.apache.fineract.scoring.exception.ScoringConfigurationException;
import org.apache.fineract.scoring.input.ScoringInputCollector;
import org.apache.fineract.scoring.input.ScoringInputCollector.LoanFacts;
import org.apache.fineract.scoring.service.ScoringAccess;
import org.apache.fineract.scoring.service.ScoringService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Re-scores a loan on request, for example after new datatable entries. The decision is recorded with trigger MANUAL
 * and never changes the loan.
 */
@Service
@CommandType(entity = "LOAN", action = "SCORE")
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class ScoreLoanCommandHandler implements NewCommandSourceHandler {

    private final ScoringService scoringService;
    private final ScoringInputCollector inputCollector;
    private final ScoringAccess access;

    @Override
    public CommandProcessingResult processCommand(final JsonCommand command) {
        final Long loanId = command.getLoanId();
        this.access.requireOwnLoan(loanId);
        final LoanFacts loan = this.inputCollector.loanFacts(loanId);
        if (loan == null || loan.clientId() == null) {
            throw new ScoringConfigurationException("loan.not.scorable", "Loan " + loanId + " does not exist or has no client", loanId);
        }
        final ScoringProductConfig config = this.scoringService.findActiveConfig(loan.productId())
                .orElseThrow(() -> new ScoringConfigurationException("product.not.configured",
                        "Scoring is off for the product of loan " + loanId, loanId));
        final ScoringDecision decision = this.scoringService.scoreAndRecord(loan, config, ScoringTrigger.MANUAL);
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(decision.getId()).withLoanId(loanId)
                .withClientId(loan.clientId()).build();
    }
}
