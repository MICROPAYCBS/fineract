/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

/**
 * A reconciliation match: statement lines and GL journal entries of one treasury account whose amounts are equal, or
 * statement lines explained with a reason (and an adjusting entry when one was posted).
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_recon_match")
public class TreasuryReconMatch extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "treasury_account_id", nullable = false)
    private Long treasuryAccountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_rule", nullable = false, length = 20)
    private TreasuryReconMatchRule rule;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TreasuryReconMatchStatus status;

    @Column(name = "matched_by", nullable = false)
    private Long matchedBy;

    @Column(name = "matched_on_date", nullable = false)
    private LocalDate matchedOnDate;

    /** Code value of {@code TreasuryReconExplanation} for an explanation. */
    @Column(name = "reason_code_value_id")
    private Long reasonCodeValueId;

    @Column(name = "note", length = 500)
    private String note;

    /** Journal transaction id of the adjusting entry an explanation posted. */
    @Column(name = "adjustment_transaction_id", length = 50)
    private String adjustmentTransactionId;

    @Column(name = "unmatched_by")
    private Long unmatchedBy;

    @Column(name = "unmatched_on_date")
    private LocalDate unmatchedOnDate;

    @Column(name = "unmatch_reason", length = 500)
    private String unmatchReason;

    public boolean isActive() {
        return this.status == TreasuryReconMatchStatus.ACTIVE;
    }
}
