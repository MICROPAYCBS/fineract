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
package org.apache.fineract.fraud.riskscore.service;

public final class RiskScoreConstants {

    public static final String SCORE_ENTITY = "CLIENTRISKSCORE";
    public static final String OVERRIDE_ENTITY = "CLIENTRISKOVERRIDE";
    public static final String SETTINGS_ENTITY = "RISKSCORESETTINGS";
    public static final String COUNTRY_ENTITY = "COUNTRYRISK";
    public static final String SIGNAL_ENTITY = "CLIENTRISKSIGNAL";

    public static final String ACTION_RECALCULATE = "RECALCULATE";
    public static final String ACTION_REVIEW = "REVIEW";
    public static final String ACTION_CREATE = "CREATE";
    public static final String ACTION_UPDATE = "UPDATE";
    public static final String ACTION_APPROVE = "APPROVE";
    public static final String ACTION_REJECT = "REJECT";
    public static final String ACTION_REMOVE = "REMOVE";
    public static final String ACTION_ACTIVATE = "ACTIVATE";

    public static final String RESOURCE = "clientriskscore";
    public static final String OVERRIDE_RESOURCE = "clientriskoverride";
    public static final String SETTINGS_RESOURCE = "riskscoresettings";
    public static final String COUNTRY_RESOURCE = "countryrisk";
    public static final String SIGNAL_RESOURCE = "clientrisksignal";

    public static final String CUSTOMER_RISK_PROFILE_CODE = "CustomerRiskProfile";
    public static final String COUNTRY_CODE = "COUNTRY";

    public static final String TIER_PARAM = "tier";
    public static final String REASON_PARAM = "reason";
    public static final String EXPIRY_DATE_PARAM = "expiryDate";
    public static final String NOTE_PARAM = "note";
    public static final String DATE_FORMAT_PARAM = "dateFormat";
    public static final String LOCALE_PARAM = "locale";
    public static final String DESCRIPTION_PARAM = "description";
    public static final String SETTINGS_PARAM = "settings";
    public static final String RISK_LEVEL_PARAM = "riskLevel";
    public static final String SOURCE_PARAM = "source";
    public static final String LIST_DATE_PARAM = "listDate";
    public static final String CONFIRMED_PARAM = "confirmed";
    public static final String NOTES_PARAM = "notes";
    public static final String CLIENT_ID_PARAM = "clientId";
    public static final String OPEN_ALERTS_PARAM = "openAlerts";
    public static final String CONFIRMED_ALERTS_PARAM = "confirmedAlerts";
    public static final String OPEN_WATCHLIST_MATCHES_PARAM = "openWatchlistMatches";

    public static final int TEXT_MAX_LENGTH = 500;
    public static final int DESCRIPTION_MAX_LENGTH = 300;
    public static final int SOURCE_MAX_LENGTH = 100;

    /** What started a calculation, kept with it. */
    public static final String TRIGGER_MANUAL = "MANUAL";
    public static final String TRIGGER_NIGHTLY = "NIGHTLY";
    public static final String TRIGGER_FRAUD_ENGINE = "FRAUD_ENGINE";
    public static final String TRIGGER_OVERRIDE = "OVERRIDE";

    private RiskScoreConstants() {}
}
