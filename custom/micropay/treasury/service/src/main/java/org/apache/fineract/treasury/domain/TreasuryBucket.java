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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

/** A ladder bucket of a rule set: the flows due from {@code fromDay} to {@code toDay} days after the as-of date. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_bucket")
public class TreasuryBucket extends AbstractPersistableCustom<Long> {

    @Column(name = "rule_set_id", nullable = false)
    private Long ruleSetId;

    @Column(name = "seq", nullable = false)
    private int sequenceNumber;

    @Column(name = "code", nullable = false, length = 20)
    private String code;

    @Column(name = "label", nullable = false, length = 100)
    private String label;

    @Column(name = "from_day", nullable = false)
    private int fromDay;

    /** Null for the open-ended last bucket. */
    @Column(name = "to_day")
    private Integer toDay;
}
