/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
