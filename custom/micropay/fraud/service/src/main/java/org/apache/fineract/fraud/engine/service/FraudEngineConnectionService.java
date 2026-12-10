/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.service;

import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.API_KEY_CHANGED;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.BASE_URL_PARAM;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.PROPERTY_API_KEY;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.PROPERTY_BASE_URL;
import static org.apache.fineract.fraud.hold.service.FraudHoldConstants.MODULE_ENABLED_PROPERTY;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection.Source;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Where the fraud engine is and the key it expects, per tenant. The stored setting (c_external_service FRAUD_ENGINE)
 * wins; when it has no base URL, fineract.module.fraud.engine-url / -api-key apply, then the privacy module's legacy
 * fineract.module.privacy.fraud-engine-url / -api-key. Resolved connections are cached per tenant for a minute; a
 * change evicts that tenant's entry. Shared with the privacy module's erasure client.
 */
@Slf4j
@Service
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class FraudEngineConnectionService {

    static final long CACHE_TTL_NANOS = TimeUnit.SECONDS.toNanos(60);

    private final FraudEngineConnectionRepository repository;
    private final FraudEngineConnectionValidator validator;
    private final String engineUrl;
    private final String engineApiKey;
    private final String legacyUrl;
    private final String legacyApiKey;
    private final LongSupplier nanoTime;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    private record Cached(FraudEngineConnection connection, long expiresAt) {
    }

    @Autowired
    public FraudEngineConnectionService(FraudEngineConnectionRepository repository, FraudEngineConnectionValidator validator,
            @Value("${" + FraudEngineConstants.ENGINE_URL_PROPERTY + ":}") String engineUrl,
            @Value("${" + FraudEngineConstants.ENGINE_API_KEY_PROPERTY + ":}") String engineApiKey,
            @Value("${" + FraudEngineConstants.LEGACY_ENGINE_URL_PROPERTY + ":}") String legacyUrl,
            @Value("${" + FraudEngineConstants.LEGACY_ENGINE_API_KEY_PROPERTY + ":}") String legacyApiKey) {
        this(repository, validator, engineUrl, engineApiKey, legacyUrl, legacyApiKey, System::nanoTime);
    }

    FraudEngineConnectionService(FraudEngineConnectionRepository repository, FraudEngineConnectionValidator validator, String engineUrl,
            String engineApiKey, String legacyUrl, String legacyApiKey, LongSupplier nanoTime) {
        this.repository = repository;
        this.validator = validator;
        this.engineUrl = FraudEngineUrls.normalize(engineUrl);
        this.engineApiKey = engineApiKey == null ? "" : engineApiKey.trim();
        this.legacyUrl = FraudEngineUrls.normalize(legacyUrl);
        this.legacyApiKey = legacyApiKey == null ? "" : legacyApiKey.trim();
        this.nanoTime = nanoTime;
    }

    /** The connection for the current tenant. */
    public FraudEngineConnection current() {
        final String tenant = tenantIdentifier();
        if (tenant == null) {
            return resolve(Map.of());
        }
        final long now = nanoTime.getAsLong();
        final Cached cached = cache.get(tenant);
        if (cached != null && now - cached.expiresAt() < 0) {
            return cached.connection();
        }
        final Map<String, String> stored;
        try {
            stored = repository.read();
        } catch (DataAccessException e) {
            log.warn("Fraud engine connection setting could not be read ({}); using the properties", e.getClass().getSimpleName());
            return resolve(Map.of());
        }
        final FraudEngineConnection connection = resolve(stored);
        cache.put(tenant, new Cached(connection, now + CACHE_TTL_NANOS));
        return connection;
    }

    /** PUT /fraud/engine/connection (command FRAUDENGINE / UPDATE). The changes never include the key. */
    public CommandProcessingResult update(JsonCommand command) {
        final FraudEngineConnectionValidator.Update update = validator.validate(command.json());
        final Map<String, String> stored = repository.read();
        final Map<String, Object> changes = new LinkedHashMap<>();
        if (update.baseUrl() != null && !update.baseUrl().equals(stored.getOrDefault(PROPERTY_BASE_URL, ""))) {
            repository.write(PROPERTY_BASE_URL, update.baseUrl());
            changes.put(BASE_URL_PARAM, update.baseUrl());
        }
        if (update.apiKey() != null && !update.apiKey().equals(stored.getOrDefault(PROPERTY_API_KEY, ""))) {
            repository.write(PROPERTY_API_KEY, update.apiKey());
            changes.put(API_KEY_CHANGED, Boolean.TRUE);
        }
        evictCurrentTenant();
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).with(changes).build();
    }

    /** Drops the current tenant's cached connection now and again after the transaction commits. */
    public void evictCurrentTenant() {
        final String tenant = tenantIdentifier();
        if (tenant == null) {
            return;
        }
        cache.remove(tenant);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCompletion(int status) {
                    cache.remove(tenant);
                }
            });
        }
    }

    FraudEngineConnection resolve(Map<String, String> stored) {
        final String storedUrl = FraudEngineUrls.normalize(stored.get(PROPERTY_BASE_URL));
        final String storedKey = stored.getOrDefault(PROPERTY_API_KEY, "").trim();
        if (!storedUrl.isEmpty()) {
            return new FraudEngineConnection(storedUrl, storedKey, Source.SETTING);
        }
        if (!engineUrl.isEmpty()) {
            return new FraudEngineConnection(engineUrl, engineApiKey, Source.PROPERTIES);
        }
        if (!legacyUrl.isEmpty()) {
            return new FraudEngineConnection(legacyUrl, legacyApiKey, Source.PROPERTIES);
        }
        // Nothing to call; a key already stored is still reported so the screen can show it is set.
        return new FraudEngineConnection("", storedKey, Source.NONE);
    }

    private static String tenantIdentifier() {
        final FineractPlatformTenant tenant = ThreadLocalContextUtil.getTenant();
        return tenant == null ? null : tenant.getTenantIdentifier();
    }
}
