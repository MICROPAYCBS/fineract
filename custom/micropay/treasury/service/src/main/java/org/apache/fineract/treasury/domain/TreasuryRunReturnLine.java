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

/** A line of a RETURN run in the return's layout: an amount, or a text (the status). */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_run_return_line")
public class TreasuryRunReturnLine extends AbstractPersistableCustom<Long> {

    @Column(name = "run_id", nullable = false)
    private Long runId;

    @Column(name = "seq", nullable = false)
    private int sequenceNumber;

    @Column(name = "section", nullable = false, length = 20)
    private String section;

    @Column(name = "line_code", nullable = false, length = 80)
    private String lineCode;

    @Column(name = "label", nullable = false, length = 200)
    private String label;

    @Column(name = "amount", precision = 19, scale = 6)
    private BigDecimal amount;

    @Column(name = "value_text", length = 50)
    private String valueText;
}
