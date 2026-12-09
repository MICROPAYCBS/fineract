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
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

/** A version of a limit as it was after a create, update, activation or deactivation. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_limit_history")
public class TreasuryLimitHistory extends AbstractPersistableCustom<Long> {

    @Column(name = "limit_id", nullable = false)
    private Long limitId;

    @Column(name = "version", nullable = false)
    private int limitVersion;

    @Column(name = "action", nullable = false, length = 20)
    private String action;

    /** The limit as JSON. */
    @Column(name = "snapshot", nullable = false, columnDefinition = "TEXT")
    private String snapshot;

    @Column(name = "changed_by")
    private Long changedBy;

    @Column(name = "changed_on_utc", nullable = false)
    private OffsetDateTime changedOnUtc;
}
