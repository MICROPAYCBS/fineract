/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.alert;

import com.micropay.fraud.engine.event.AccountType;
import com.micropay.fraud.engine.event.TransactionKind;
import com.micropay.fraud.engine.rule.RuleHit;
import com.micropay.fraud.engine.scoring.Severity;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * An alert as the dashboard sees it. Transaction fields ({@code transactionRef} to {@code currency}) are null on a
 * watchlist alert, whose {@code occurredAt} is when the client was screened and whose matches are in
 * {@code watchlistMatches}. In the queue listing {@code reasons} holds only the strongest reason, and
 * {@code watchlistMatches} and {@code history} are empty. {@code ruleSetVersion} is the version of the fraud rules it
 * was raised under (null: the engine's own settings).
 */
public record AlertData(Long id, String tenantId, AlertType type, Long transactionRef, AccountType accountType, Long accountId,
        Long clientId, TransactionKind kind, BigDecimal amount, String currency, Instant occurredAt, int riskScore, Severity severity,
        AlertStatus status, AlertVerdict verdict, String assignedTo, String note, Long fineractHoldId, Instant createdAt, Instant updatedAt,
        Integer ruleSetVersion, List<RuleHit> reasons, List<WatchlistMatchData> watchlistMatches, List<AlertHistoryEntry> history) {

    public AlertData withDetails(List<RuleHit> newReasons, List<WatchlistMatchData> newMatches, List<AlertHistoryEntry> newHistory) {
        return new AlertData(id, tenantId, type, transactionRef, accountType, accountId, clientId, kind, amount, currency, occurredAt,
                riskScore, severity, status, verdict, assignedTo, note, fineractHoldId, createdAt, updatedAt, ruleSetVersion, newReasons,
                newMatches, newHistory);
    }

    /**
     * The alert as listed in the queue: only its strongest reason, no matches or history.
     */
    public AlertData withTopReason(RuleHit topReason) {
        return new AlertData(id, tenantId, type, transactionRef, accountType, accountId, clientId, kind, amount, currency, occurredAt,
                riskScore, severity, status, verdict, assignedTo, note, fineractHoldId, createdAt, updatedAt, ruleSetVersion,
                topReason == null ? List.of() : List.of(topReason), List.of(), List.of());
    }
}
