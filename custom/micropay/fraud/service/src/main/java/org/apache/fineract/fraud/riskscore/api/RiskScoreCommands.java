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
package org.apache.fineract.fraud.riskscore.api;

import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.ACTION_ACTIVATE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.ACTION_APPROVE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.ACTION_CREATE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.ACTION_RECALCULATE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.ACTION_REJECT;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.ACTION_REMOVE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.ACTION_REVIEW;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.ACTION_UPDATE;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.COUNTRY_ENTITY;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.OVERRIDE_ENTITY;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.SCORE_ENTITY;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.SETTINGS_ENTITY;
import static org.apache.fineract.fraud.riskscore.service.RiskScoreConstants.SIGNAL_ENTITY;

import org.apache.fineract.commands.domain.CommandWrapper;

/**
 * The commands of the risk scoring API, built here so the module needs no change to the shared command builder.
 */
final class RiskScoreCommands {

    static final String ACTION_DELETE = "DELETE";

    private RiskScoreCommands() {}

    static CommandWrapper recalculate(Long clientId, String json) {
        return wrap(ACTION_RECALCULATE, SCORE_ENTITY, clientId, clientId, "/clients/" + clientId + "/riskscore?command=recalculate", json);
    }

    static CommandWrapper review(Long clientId, String json) {
        return wrap(ACTION_REVIEW, SCORE_ENTITY, clientId, clientId, "/clients/" + clientId + "/riskscore?command=review", json);
    }

    static CommandWrapper requestOverride(Long clientId, String json) {
        return wrap(ACTION_CREATE, OVERRIDE_ENTITY, clientId, null, "/clients/" + clientId + "/riskscore/overrides", json);
    }

    static CommandWrapper decideOverride(String action, Long clientId, Long overrideId, String json) {
        return wrap(action, OVERRIDE_ENTITY, clientId, overrideId,
                "/clients/" + clientId + "/riskscore/overrides/" + overrideId + "?command=" + action.toLowerCase(java.util.Locale.ROOT),
                json);
    }

    static boolean isOverrideAction(String action) {
        return ACTION_APPROVE.equals(action) || ACTION_REJECT.equals(action) || ACTION_REMOVE.equals(action);
    }

    static CommandWrapper reportSignals(String json) {
        return wrap(ACTION_UPDATE, SIGNAL_ENTITY, null, null, "/fraud/riskscore/signals", json);
    }

    static CommandWrapper createSettings(String json) {
        return wrap(ACTION_CREATE, SETTINGS_ENTITY, null, null, "/fraud/riskscore/settings", json);
    }

    static CommandWrapper updateSettings(Long id, String json) {
        return wrap(ACTION_UPDATE, SETTINGS_ENTITY, null, id, "/fraud/riskscore/settings/" + id, json);
    }

    static CommandWrapper activateSettings(Long id, String json) {
        return wrap(ACTION_ACTIVATE, SETTINGS_ENTITY, null, id, "/fraud/riskscore/settings/" + id + "?command=activate", json);
    }

    static CommandWrapper deleteSettings(Long id) {
        return wrap(ACTION_DELETE, SETTINGS_ENTITY, null, id, "/fraud/riskscore/settings/" + id, "{}");
    }

    static CommandWrapper updateCountry(Long countryId, String json) {
        return wrap(ACTION_UPDATE, COUNTRY_ENTITY, null, countryId, "/fraud/riskscore/countries/" + countryId, json);
    }

    private static CommandWrapper wrap(String action, String entity, Long clientId, Long entityId, String href, String json) {
        return new CommandWrapper(null, null, clientId, null, null, action, entity, entityId, null, href,
                json == null || json.isBlank() ? "{}" : json, null, null, null, null, null, null, null, null, null);
    }
}
