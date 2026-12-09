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
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

/**
 * Link from a treasury event to the journal transaction it posted.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_posting")
public class TreasuryPosting extends AbstractPersistableCustom<Long> {

    @Enumerated(EnumType.STRING)
    @Column(name = "treasury_event_type", nullable = false, length = 30)
    private TreasuryEventType eventType;

    @Column(name = "treasury_event_id", nullable = false)
    private Long eventId;

    @Column(name = "transaction_id", nullable = false, length = 100)
    private String transactionId;

    @Column(name = "created_on_utc", nullable = false)
    private OffsetDateTime createdOnUtc;
}
