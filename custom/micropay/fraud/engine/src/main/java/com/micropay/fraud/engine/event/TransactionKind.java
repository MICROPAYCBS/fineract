/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.event;

public enum TransactionKind {

    DEPOSIT(false), WITHDRAWAL(true), LOAN_DISBURSAL(false), LOAN_REPAYMENT(true), REVERSAL(false);

    private final boolean debit;

    TransactionKind(boolean debit) {
        this.debit = debit;
    }

    /**
     * True when money leaves the client: a withdrawal, or a loan repayment paid out of the client's funds.
     */
    public boolean isDebit() {
        return debit;
    }

    /**
     * True when money reaches the client: a deposit or a loan disbursal.
     */
    public boolean isCredit() {
        return this == DEPOSIT || this == LOAN_DISBURSAL;
    }
}
