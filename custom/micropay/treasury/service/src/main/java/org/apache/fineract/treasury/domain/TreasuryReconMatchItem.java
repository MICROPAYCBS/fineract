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
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

/**
 * One side of a match: a statement line or a journal entry, with its signed amount.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_recon_match_item")
public class TreasuryReconMatchItem extends AbstractPersistableCustom<Long> {

    @Column(name = "match_id", nullable = false)
    private Long matchId;

    @Column(name = "statement_line_id")
    private Long statementLineId;

    @Column(name = "journal_entry_id")
    private Long journalEntryId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 6)
    private BigDecimal amount;

    public static TreasuryReconMatchItem line(final Long matchId, final Long lineId, final BigDecimal amount) {
        final TreasuryReconMatchItem item = new TreasuryReconMatchItem();
        item.setMatchId(matchId);
        item.setStatementLineId(lineId);
        item.setAmount(amount);
        return item;
    }

    public static TreasuryReconMatchItem entry(final Long matchId, final Long journalEntryId, final BigDecimal amount) {
        final TreasuryReconMatchItem item = new TreasuryReconMatchItem();
        item.setMatchId(matchId);
        item.setJournalEntryId(journalEntryId);
        item.setAmount(amount);
        return item;
    }
}
