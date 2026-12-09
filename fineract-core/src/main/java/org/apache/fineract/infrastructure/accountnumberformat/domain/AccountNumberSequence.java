/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.accountnumberformat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

@Entity
@Table(name = "m_account_number_sequence", uniqueConstraints = {
        @UniqueConstraint(columnNames = { "scope_key" }, name = "uk_account_number_sequence_scope_key") })
@Getter
@Setter
@NoArgsConstructor
public class AccountNumberSequence extends AbstractPersistableCustom<Long> {

    @Column(name = "scope_key", length = 100, nullable = false, unique = true)
    private String scopeKey;

    @Column(name = "last_value", nullable = false)
    private Long lastValue = 0L;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public AccountNumberSequence(final String scopeKey) {
        this.scopeKey = scopeKey;
        this.lastValue = 0L;
    }
}
