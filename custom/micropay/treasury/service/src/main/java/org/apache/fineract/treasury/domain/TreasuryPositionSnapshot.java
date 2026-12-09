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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

/**
 * Day-end position of one treasury account. A rerun for the same business date overwrites the row.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_position_snapshot")
public class TreasuryPositionSnapshot extends AbstractPersistableCustom<Long> {

    @Column(name = "treasury_account_id", nullable = false)
    private Long treasuryAccountId;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "gl_balance", nullable = false, precision = 19, scale = 6)
    private BigDecimal glBalance;

    @Column(name = "pending_in", nullable = false, precision = 19, scale = 6)
    private BigDecimal pendingIn;

    @Column(name = "pending_out", nullable = false, precision = 19, scale = 6)
    private BigDecimal pendingOut;

    @Enumerated(EnumType.STRING)
    @Column(name = "level_status", nullable = false, length = 20)
    private TreasuryLevelStatus levelStatus;

    @Column(name = "created_on_utc", nullable = false)
    private OffsetDateTime createdOnUtc;
}
