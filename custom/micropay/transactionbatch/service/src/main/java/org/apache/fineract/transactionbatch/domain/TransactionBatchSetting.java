/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.transactionbatch.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One clearing GL and one suspense GL per currency. */
@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "m_txn_batch_setting")
public class TransactionBatchSetting {

    @Id
    @Column(name = "currency_code", length = 3)
    private String currencyCode;

    @Column(name = "clearing_gl_account_id", nullable = false)
    private Long clearingGlAccountId;

    @Column(name = "suspense_gl_account_id", nullable = false)
    private Long suspenseGlAccountId;
}
