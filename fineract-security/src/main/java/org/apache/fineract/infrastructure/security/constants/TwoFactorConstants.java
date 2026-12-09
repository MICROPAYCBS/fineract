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
/*
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.security.constants;

public final class TwoFactorConstants {

    private TwoFactorConstants() {

    }

    public static final String ACCESSTOKEN_RESOURCE_NAME = "TWOFACTOR_ACCESSTOKEN";

    public static final String SMS_DELIVERY_METHOD_NAME = "sms";
    public static final String EMAIL_DELIVERY_METHOD_NAME = "email";
    public static final String TOTP_DELIVERY_METHOD_NAME = "totp";

    public static final String BYPASS_TWO_FACTOR_PERMISSION = "BYPASS_TWOFACTOR";

    public static final String REVOCATION_REASON_SUPERSEDED = "SUPERSEDED_BY_NEW_LOGIN";
    public static final String REVOCATION_REASON_ADMIN = "REVOKED_BY_ADMIN";
    public static final String USERSESSION_RESOURCE_NAME = "USERSESSION";
    public static final String SESSION_SUPERSEDED_REASON_HEADER = "Fineract-Platform-Reason";
    public static final String SESSION_SUPERSEDED_REASON_VALUE = "session-superseded";

    public static final String TOTP_ISSUER = "MicroPay";

}
