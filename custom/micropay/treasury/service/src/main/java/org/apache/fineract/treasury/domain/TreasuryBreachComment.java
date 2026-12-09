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

/** A comment on a breach: by a user, or recorded by the engine (SYSTEM) on escalation, clearing or acknowledgement. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_breach_comment")
public class TreasuryBreachComment extends AbstractPersistableCustom<Long> {

    @Column(name = "breach_id", nullable = false)
    private Long breachId;

    /** USER, ACKNOWLEDGE, RESOLVE or SYSTEM. */
    @Column(name = "kind", nullable = false, length = 20)
    private String kind;

    @Column(name = "comment_text", nullable = false, length = 2000)
    private String comment;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_on_utc", nullable = false)
    private OffsetDateTime createdOnUtc;
}
