/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.cashpayout;

public final class CashPayoutConstants {

    public static final String ENTITY = "CASHPAYOUT";
    public static final String CREATE = "CREATE";
    public static final String READ_PERMISSION = "READ_CASHPAYOUT";

    /** Cashier transactions written by a payout carry this entity type, with the payout id as entity id. */
    public static final String CASHIER_TXN_ENTITY_TYPE = "cashpayout";

    /** Cash received into a till against an income, asset or liability account: the same record, direction IN. */
    public static final String PAYIN_ENTITY = "CASHPAYIN";
    public static final String PAYIN_READ_PERMISSION = "READ_CASHPAYIN";
    public static final String PAYIN_CASHIER_TXN_ENTITY_TYPE = "cashpayin";

    public static final String DIRECTION_OUT = "OUT";
    public static final String DIRECTION_IN = "IN";

    public static final int TEXT_MAX_LENGTH = 200;
    public static final int PAYEE_MAX_LENGTH = 100;
    public static final int REFERENCE_MAX_LENGTH = 50;

    private CashPayoutConstants() {}
}
