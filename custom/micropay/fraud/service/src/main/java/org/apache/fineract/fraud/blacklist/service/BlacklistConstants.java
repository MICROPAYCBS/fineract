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
package org.apache.fineract.fraud.blacklist.service;

public final class BlacklistConstants {

    public static final String ENTITY_NAME = "CLIENTBLACKLIST";
    public static final String CATEGORY_ENTITY_NAME = "BLACKLISTCATEGORY";
    public static final String RESOURCE_NAME = "clientblacklist";
    public static final String CATEGORY_RESOURCE_NAME = "blacklistcategory";
    public static final String ACTION_REMOVE = "REMOVE";

    /** Code holding the reasons a customer is blacklisted, managed under Codes. */
    public static final String REASON_CODE_NAME = "BlacklistReason";

    public static final String REASON_ID_PARAM = "reasonId";
    public static final String CATEGORY_ID_PARAM = "categoryId";
    public static final String RISK_ID_PARAM = "riskId";
    public static final String SOURCE_TYPE_PARAM = "sourceType";
    public static final String REFERENCE_PARAM = "reference";
    public static final String START_DATE_PARAM = "startDate";
    public static final String END_DATE_PARAM = "endDate";
    public static final String REVIEW_DATE_PARAM = "reviewDate";
    public static final String COMMENTS_PARAM = "comments";
    public static final String NOTE_PARAM = "note";
    public static final String DATE_FORMAT_PARAM = "dateFormat";
    public static final String LOCALE_PARAM = "locale";

    public static final String CATEGORY_CODE_PARAM = "categoryCode";
    public static final String DESCRIPTION_PARAM = "description";
    public static final String RISK_LEVEL_PARAM = "riskLevel";
    public static final String REGULATORY_PARAM = "regulatory";
    public static final String AML_RELEVANT_PARAM = "amlRelevant";

    public static final int REFERENCE_MAX_LENGTH = 200;
    public static final int COMMENTS_MAX_LENGTH = 300;
    public static final int CATEGORY_CODE_MAX_LENGTH = 30;
    public static final int DESCRIPTION_MAX_LENGTH = 100;
    public static final int RISK_LEVEL_MAX_LENGTH = 20;

    private BlacklistConstants() {}
}
