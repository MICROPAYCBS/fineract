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
package org.apache.fineract.fraud.ruleset.service;

public final class FraudRuleSetConstants {

    public static final String ENTITY = "FRAUDRULESET";
    public static final String RESOURCE = "fraudruleset";

    public static final String ACTION_CREATE = "CREATE";
    public static final String ACTION_UPDATE = "UPDATE";
    public static final String ACTION_DELETE = "DELETE";
    public static final String ACTION_SUBMIT = "SUBMIT";
    public static final String ACTION_APPROVE = "APPROVE";
    public static final String ACTION_REJECT = "REJECT";
    public static final String ACTION_CANCEL = "CANCEL";

    /** Stored statuses. An APPROVED version shows as SCHEDULED, ACTIVE or RETIRED by its effective time. */
    public static final String DRAFT = "DRAFT";
    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String CANCELLED = "CANCELLED";
    public static final String SCHEDULED = "SCHEDULED";
    public static final String ACTIVE = "ACTIVE";
    public static final String RETIRED = "RETIRED";

    public static final String DESCRIPTION_PARAM = "description";
    public static final String SETTINGS_PARAM = "settings";
    public static final String EFFECTIVE_FROM_PARAM = "effectiveFrom";
    public static final String REASON_PARAM = "reason";

    public static final int DESCRIPTION_MAX_LENGTH = 300;
    public static final int REASON_MAX_LENGTH = 500;

    private FraudRuleSetConstants() {}
}
