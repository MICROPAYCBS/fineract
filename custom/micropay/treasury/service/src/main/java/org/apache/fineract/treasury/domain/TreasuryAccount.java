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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

/**
 * A place treasury cash sits: a bank or central bank account, a mobile money wallet, a vault or an agent float pool.
 * Each is linked to one asset GL account in one office and currency; its balance is always read from the GL, never kept
 * here.
 */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_treasury_account")
public class TreasuryAccount extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "code", nullable = false, length = 50, unique = true)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 30)
    private TreasuryAccountType accountType;

    @Column(name = "gl_account_id", nullable = false)
    private Long glAccountId;

    @Column(name = "office_id", nullable = false)
    private Long officeId;

    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    /** Plain text until counterparties are registered (phase 2). */
    @Column(name = "counterparty_name", length = 150)
    private String counterpartyName;

    @Column(name = "external_account_number", length = 100)
    private String externalAccountNumber;

    @Column(name = "min_balance", precision = 19, scale = 6)
    private BigDecimal minBalance;

    @Column(name = "max_balance", precision = 19, scale = 6)
    private BigDecimal maxBalance;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TreasuryAccountStatus status;

    public boolean isActive() {
        return this.status == TreasuryAccountStatus.ACTIVE;
    }
}
