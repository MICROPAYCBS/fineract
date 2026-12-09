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

/** A TRUST treasury account: the institution holding it and its trustee. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_trust_account")
public class TreasuryTrustAccount extends AbstractPersistableCustom<Long> {

    @Column(name = "treasury_account_id", nullable = false, unique = true)
    private Long treasuryAccountId;

    @Column(name = "bank_counterparty_id")
    private Long bankCounterpartyId;

    @Column(name = "trustee_name", length = 150)
    private String trusteeName;

    @Column(name = "trust_deed_reference", length = 100)
    private String trustDeedReference;

    @Column(name = "last_modified_by")
    private Long lastModifiedBy;

    @Column(name = "last_modified_on_utc")
    private OffsetDateTime lastModifiedOnUtc;
}
