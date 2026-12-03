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
package com.micropay.fineract.organisation.cashvariance;

public final class CashVarianceConstants {

    public static final String ENTITY = "CASHVARIANCE";
    public static final String DECLARE = "DECLARE";
    public static final String APPROVE = "APPROVE";
    public static final String REJECT = "REJECT";
    public static final String RECOVER = "RECOVER";
    public static final String WRITEOFF = "WRITEOFF";
    public static final String CLEAR = "CLEAR";
    public static final String READ_PERMISSION = "READ_CASHVARIANCE";

    public static final String TYPE_SHORTAGE = "SHORTAGE";
    public static final String TYPE_OVERAGE = "OVERAGE";

    /** Declared by the cashier, waiting for a supervisor. Nothing is posted yet. */
    public static final String STATUS_PENDING = "PENDING";
    /** Approved and posted. A balance is still outstanding. */
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    /** Approved and nothing outstanding: fully recovered, written off or cleared. */
    public static final String STATUS_CLEARED = "CLEARED";

    public static final int TEXT_MAX_LENGTH = 200;

    private CashVarianceConstants() {}
}
