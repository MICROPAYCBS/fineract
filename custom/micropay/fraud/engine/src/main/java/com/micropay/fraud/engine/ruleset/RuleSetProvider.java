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
package com.micropay.fraud.engine.ruleset;

import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.config.RuleSet;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * The fraud rules each tenant is scored with. Holds the version in force and the next scheduled one as last read from
 * Fineract, switches to the scheduled one at its effective time without waiting for the next read, and keeps the last
 * read in the engine database so a restart while Fineract is down uses it. A tenant never read is scored with the
 * engine's own fraud.* settings.
 */
@Slf4j
@Component
public class RuleSetProvider {

    private final FraudEngineProperties properties;
    private final RuleSetCacheRepository cache;
    private final JsonMapper json;
    private final Clock clock;
    private final RuleSet fallback;
    private final Map<String, TenantRules> tenants = new ConcurrentHashMap<>();

    public RuleSetProvider(FraudEngineProperties properties, RuleSetCacheRepository cache, JsonMapper json, Clock clock) {
        this.properties = properties;
        this.cache = cache;
        this.json = json;
        this.clock = clock;
        this.fallback = RuleSet.fromProperties(properties);
    }

    /** The versions read for one tenant and how the last reads went. */
    private static final class TenantRules {

        private RuleSet current;
        private RuleSet next;
        private Instant lastChecked;
        private Instant lastSuccess;
        private String lastError;
    }

    /** The rules to score this tenant's transaction with now. */
    public RuleSet forTenant(String tenantId) {
        final TenantRules state = state(tenantId);
        synchronized (state) {
            promote(tenantId, state, clock.instant());
            return state.current != null ? state.current : fallback;
        }
    }

    /**
     * Takes a fresh read of /fraud/rulesets/effective for the tenant and keeps it in the engine database.
     *
     * @throws IllegalArgumentException
     *             when the answer cannot be used; the rules in use stay
     */
    public void accept(String tenantId, String payload) {
        final RuleSet[] read = parse(payload, RuleSet.Source.FINERACT);
        final Instant now = clock.instant();
        final TenantRules state = state(tenantId);
        synchronized (state) {
            final Integer before = state.current == null ? null : state.current.version();
            state.current = read[0];
            state.next = read[1];
            state.lastChecked = now;
            state.lastSuccess = now;
            state.lastError = null;
            promote(tenantId, state, now);
            if (state.current != null && !Objects.equals(before, state.current.version())) {
                log.info("Tenant {} is now scored with fraud rules version {} (was {})", tenantId, state.current.version(),
                        before == null ? "the engine settings" : "version " + before);
            }
        }
        cache.save(tenantId, payload, now);
    }

    /** A read failed: the rules in use stay. */
    public void failed(String tenantId, String error) {
        final TenantRules state = state(tenantId);
        synchronized (state) {
            state.lastChecked = clock.instant();
            state.lastError = error;
        }
    }

    public List<RuleSetStatus> status() {
        final TreeSet<String> names = new TreeSet<>(properties.watchlist().tenants());
        names.addAll(tenants.keySet());
        final List<RuleSetStatus> all = new ArrayList<>();
        for (String tenantId : names) {
            all.add(status(tenantId));
        }
        return all;
    }

    public RuleSetStatus status(String tenantId) {
        final TenantRules state = state(tenantId);
        synchronized (state) {
            final Instant now = clock.instant();
            promote(tenantId, state, now);
            final RuleSet in = state.current != null ? state.current : fallback;
            final boolean stale = state.lastSuccess == null
                    || state.lastSuccess.isBefore(now.minusMillis(properties.ruleSets().staleAfterMs()));
            return new RuleSetStatus(tenantId, in.source().name(), in.version(), iso(in.effectiveFrom()),
                    state.next == null ? null : state.next.version(), state.next == null ? null : iso(state.next.effectiveFrom()),
                    iso(state.lastChecked), iso(state.lastSuccess), state.lastError, stale);
        }
    }

    private TenantRules state(String tenantId) {
        return tenants.computeIfAbsent(tenantId == null ? "default" : tenantId, this::loadCached);
    }

    private TenantRules loadCached(String tenantId) {
        final TenantRules state = new TenantRules();
        try {
            cache.find(tenantId).ifPresent(cached -> {
                final RuleSet[] read = parse(cached.payload(), RuleSet.Source.CACHE);
                state.current = read[0];
                state.next = read[1];
                log.info("Tenant {}: fraud rules version {} from the engine database (read from Fineract at {})", tenantId,
                        read[0] == null ? null : read[0].version(), cached.fetchedAt());
            });
        } catch (IllegalArgumentException | org.springframework.dao.DataAccessException e) {
            log.warn("Tenant {}: the fraud rules kept in the engine database cannot be used ({}); scoring with the engine settings until "
                    + "Fineract answers", tenantId, e.getMessage());
        }
        return state;
    }

    private void promote(String tenantId, TenantRules state, Instant now) {
        if (state.next != null && state.next.effectiveFrom() != null && !now.isBefore(state.next.effectiveFrom())) {
            log.info("Tenant {}: fraud rules version {} took effect at {}", tenantId, state.next.version(), state.next.effectiveFrom());
            state.current = state.next.withSource(state.current == null ? state.next.source() : state.current.source());
            state.next = null;
        }
    }

    /** @return the version in force and the next scheduled one (either may be null) */
    @SuppressWarnings("unchecked")
    RuleSet[] parse(String payload, RuleSet.Source source) {
        final Map<String, Object> body;
        try {
            body = json.readValue(payload, Map.class);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("The fraud rules are not valid JSON: " + e.getOriginalMessage(), e);
        }
        return new RuleSet[] { version(body.get("current"), source), version(body.get("next"), source) };
    }

    @SuppressWarnings("unchecked")
    private RuleSet version(Object value, RuleSet.Source source) {
        if (!(value instanceof Map<?, ?> map)) {
            return null;
        }
        final Map<String, Object> version = (Map<String, Object>) map;
        if (!(version.get("settings") instanceof Map<?, ?> settings)) {
            throw new IllegalArgumentException("A fraud rules version has no settings");
        }
        final Integer number = version.get("versionNo") instanceof Number n ? n.intValue() : null;
        final Instant effective;
        try {
            effective = version.get("effectiveFrom") == null ? null
                    : OffsetDateTime.parse(String.valueOf(version.get("effectiveFrom"))).toInstant();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Fraud rules version " + number + " has no valid effective time", e);
        }
        try {
            return RuleSet.fromSettings((Map<String, Object>) settings, number, effective, source, properties);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Fraud rules version " + number + ": " + e.getMessage(), e);
        }
    }

    private static String iso(Instant at) {
        return at == null ? null : at.toString();
    }
}
