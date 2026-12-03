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
package org.apache.fineract.fraud.riskscore.listener;

import static org.apache.fineract.fraud.hold.service.FraudHoldConstants.MODULE_ENABLED_PROPERTY;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.fraud.riskscore.data.RiskOverrideStatus;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.fraud.riskscore.data.StoredRiskScore;
import org.apache.fineract.fraud.riskscore.service.RiskOverrideService;
import org.apache.fineract.fraud.riskscore.service.RiskScoreRepository;
import org.apache.fineract.fraud.riskscore.service.RiskScoreService;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.hooks.event.HookEvent;
import org.apache.fineract.infrastructure.hooks.event.HookEventSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;

/**
 * Recalculates a customer's score after a change that can move it: the customer's details, compliance profile,
 * addresses, beneficial owners or blacklist entries. Fineract publishes every processed command as a hook event once
 * its transaction is committed; this runs on the event thread, so a failure here never undoes the change.
 * <p>
 * A risk profile changed on the customer's details becomes an override waiting for approval, and the profile goes back
 * to the tier in effect until it is approved.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class RiskScoreHookListener implements ApplicationListener<HookEvent> {

    static final Set<String> ENTITIES = Set.of("CLIENT", "COMPLIANCEPROFILE", "ADDRESS", "CLIENTUBO", "CLIENTBLACKLIST");
    private static final Set<String> IGNORED_CLIENT_ACTIONS = Set.of("DELETE", "READ");
    private static final String RISK_PROFILE_PARAM = "customerRiskProfileId";

    private final RiskScoreService scoreService;
    private final RiskOverrideService overrideService;
    private final RiskScoreRepository repository;

    @Override
    public void onApplicationEvent(final HookEvent event) {
        final HookEventSource source = (HookEventSource) event.getSource();
        if (!relevant(source.getEntityName(), source.getActionName())) {
            return;
        }
        try {
            ThreadLocalContextUtil.init(event.getContext());
            final JsonObject payload = JsonParser.parseString(event.getPayload()).getAsJsonObject();
            if (payload.has("status") && "Exception".equals(string(payload.get("status")))) {
                return;
            }
            final Long clientId = clientId(source.getEntityName(), payload).orElse(null);
            if (clientId == null) {
                return;
            }
            if ("CLIENT".equals(source.getEntityName()) && "UPDATE".equals(source.getActionName())) {
                profileEdit(clientId, payload, event.getAppUser() == null ? null : event.getAppUser().getId());
            }
            scoreService.recalculateSeparately(clientId, source.getEntityName() + "_" + source.getActionName());
        } catch (RuntimeException e) {
            log.warn("Could not recalculate the risk score after {} {}: {}", source.getEntityName(), source.getActionName(), e.getMessage(),
                    e);
        } finally {
            ThreadLocalContextUtil.reset();
        }
    }

    static boolean relevant(String entity, String action) {
        return ENTITIES.contains(entity) && !IGNORED_CLIENT_ACTIONS.contains(action);
    }

    /** The customer of the command: from the result, or the resource itself when a customer was created. */
    static Optional<Long> clientId(String entity, JsonObject payload) {
        final Long fromResult = number(payload.get("clientId"));
        if (fromResult != null) {
            return Optional.of(fromResult);
        }
        if ("CLIENT".equals(entity) && payload.has("response") && payload.get("response").isJsonObject()) {
            final JsonObject response = payload.getAsJsonObject("response");
            final Long id = number(response.get("clientId"));
            return Optional.ofNullable(id != null ? id : number(response.get("resourceId")));
        }
        return Optional.empty();
    }

    private void profileEdit(Long clientId, JsonObject payload, Long userId) {
        if (userId == null || !payload.has("request") || !payload.get("request").isJsonObject()) {
            return;
        }
        final Long profileId = number(payload.getAsJsonObject("request").get(RISK_PROFILE_PARAM));
        if (profileId == null) {
            return;
        }
        final Map<Long, String> values = repository.profileValues();
        final RiskTier asked = RiskTier.fromProfileName(values.get(profileId)).orElse(null);
        final RiskTier inEffect = repository.findScore(clientId).map(StoredRiskScore::effectiveTier).orElse(null);
        if (asked == null || inEffect == null || asked == inEffect
                || repository.findOverrideByStatus(clientId, RiskOverrideStatus.PENDING).isPresent()) {
            return;
        }
        overrideService.request(clientId, asked, "Risk profile changed to " + values.get(profileId) + " on the customer's details.", null,
                userId);
    }

    private static Long number(JsonElement element) {
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        try {
            return element.getAsLong();
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String string(JsonElement element) {
        return element == null || element.isJsonNull() || !element.isJsonPrimitive() ? null : element.getAsString();
    }
}
