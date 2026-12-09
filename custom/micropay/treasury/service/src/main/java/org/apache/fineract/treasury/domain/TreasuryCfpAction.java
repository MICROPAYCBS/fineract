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

/** An action of a trigger, in its order. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_cfp_action")
public class TreasuryCfpAction extends AbstractPersistableCustom<Long> {

    @Column(name = "trigger_id", nullable = false)
    private Long triggerId;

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
}
