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

/** A deal held in trust for e-money holders, under a TRUST account. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_trust_holding")
public class TreasuryTrustHolding extends AbstractPersistableCustom<Long> {

    @Column(name = "deal_id", nullable = false, unique = true)
    private Long dealId;

    @Column(name = "trust_account_id", nullable = false)
    private Long trustAccountId;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_on_utc", nullable = false)
    private OffsetDateTime createdOnUtc;
}
