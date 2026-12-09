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
import org.apache.fineract.treasury.stress.ActionStatus;

/** An action of an activation, copied from the trigger. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_cfp_activation_action")
public class TreasuryCfpActivationAction extends AbstractPersistableCustom<Long> {

    @Column(name = "activation_id", nullable = false)
    private Long activationId;

    @Column(name = "action_id")
    private Long actionId;

    @Column(name = "seq", nullable = false)
    private int sequenceNumber;

    @Column(name = "description", nullable = false, length = 500)
    private String description;

    @Column(name = "owner_role_id")
    private Long ownerRoleId;

    @Column(name = "owner_user_id")
    private Long ownerUserId;

    @Column(name = "funding_line_id")
    private Long fundingLineId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private ActionStatus status;

    @Column(name = "completed_by")
    private Long completedBy;

    @Column(name = "completed_on_utc")
    private OffsetDateTime completedOnUtc;

    @Column(name = "comment_text", length = 2000)
    private String comment;
}
