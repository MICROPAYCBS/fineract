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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.Gson;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection.Source;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FraudEngineConnectionServiceTest {

    private final FraudEngineConnectionRepository repository = mock(FraudEngineConnectionRepository.class);
    private final AtomicLong clock = new AtomicLong();

    @BeforeEach
    void setUp() {
        tenant("default");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void theStoredSettingWins() {
        final var connection = service("http://props:1", "pk", "http://legacy:2", "lk")
                .resolve(Map.of("base_url", "https://setting:3/", "api_key", "sk"));
        assertEquals(Source.SETTING, connection.source());
        assertEquals("https://setting:3", connection.baseUrl());
        assertEquals("sk", connection.apiKey());
        assertTrue(connection.configured());
    }

    @Test
    void withoutAStoredAddressTheFraudPropertiesThenTheLegacyOnesApply() {
        final Map<String, String> keyOnly = Map.of("base_url", "", "api_key", "sk");
        final var fraud = service("http://props:1", "pk", "http://legacy:2", "lk").resolve(keyOnly);
        assertEquals(Source.PROPERTIES, fraud.source());
        assertEquals("http://props:1", fraud.baseUrl());
        assertEquals("pk", fraud.apiKey());

        final var legacy = service("", "", "http://legacy:2/", "lk").resolve(keyOnly);
        assertEquals(Source.PROPERTIES, legacy.source());
        assertEquals("http://legacy:2", legacy.baseUrl());
        assertEquals("lk", legacy.apiKey());

        final var none = service("", "", "", "").resolve(keyOnly);
        assertEquals(Source.NONE, none.source());
        assertEquals("", none.baseUrl());
        assertTrue(none.apiKeySet(), "a stored key is still reported");
        assertFalse(none.configured());
    }

    @Test
    void configuredNeedsAValidAddressAndAKey() {
        assertFalse(new FraudEngineConnection("https://fraud.example", "", Source.SETTING).configured());
        assertFalse(new FraudEngineConnection("fraud.example", "k", Source.SETTING).configured());
        assertTrue(new FraudEngineConnection("https://fraud.example", "k", Source.SETTING).configured());
    }

    @Test
    void theConnectionDataNeverCarriesTheKey() {
        final var connection = new FraudEngineConnection("https://fraud.example", "top-secret-key", Source.SETTING);
        final String json = new Gson().toJson(connection.toData());
        assertFalse(json.contains("top-secret-key"));
        assertEquals("{\"baseUrl\":\"https://fraud.example\",\"apiKeySet\":true,\"configured\":true,\"source\":\"SETTING\"}", json);
        assertFalse(connection.toString().contains("top-secret-key"));
    }

    @Test
    void connectionsAreCachedPerTenantForAMinute() {
        final FraudEngineConnectionService service = service("", "", "", "");
        when(repository.read()).thenReturn(Map.of("base_url", "https://a.example", "api_key", "k"));
        service.current();
        service.current();
        verify(repository, times(1)).read();

        tenant("other");
        service.current();
        verify(repository, times(2)).read();

        clock.addAndGet(TimeUnit.SECONDS.toNanos(61));
        service.current();
        verify(repository, times(3)).read();
    }

    @Test
    void anUpdateStoresTheChangesEvictsTheCacheAndNeverReportsTheKey() {
        final FraudEngineConnectionService service = service("", "", "", "");
        when(repository.read()).thenReturn(Map.of("base_url", "https://old.example", "api_key", "old"));
        service.current();

        final var result = service.update(command("{\"baseUrl\":\"https://new.example/\",\"apiKey\":\"new-secret\"}"));

        verify(repository).write("base_url", "https://new.example");
        verify(repository).write("api_key", "new-secret");
        assertEquals(Map.of("baseUrl", "https://new.example", "apiKeyChanged", true), result.getChanges());
        assertFalse(result.getChanges().toString().contains("new-secret"));

        service.current();
        verify(repository, times(3)).read(); // the cached entry was dropped
    }

    @Test
    void anUnchangedValueIsNotWritten() {
        final FraudEngineConnectionService service = service("", "", "", "");
        when(repository.read()).thenReturn(Map.of("base_url", "https://same.example", "api_key", "same"));
        final var result = service.update(command("{\"baseUrl\":\"https://same.example\",\"apiKey\":\"same\"}"));
        verify(repository, never()).write(anyString(), anyString());
        assertTrue(result.getChanges() == null || result.getChanges().isEmpty());
    }

    private FraudEngineConnectionService service(String url, String key, String legacyUrl, String legacyKey) {
        return new FraudEngineConnectionService(repository, new FraudEngineConnectionValidator(new FromJsonHelper()), url, key, legacyUrl,
                legacyKey, clock::get);
    }

    private static JsonCommand command(String json) {
        final FromJsonHelper helper = new FromJsonHelper();
        return JsonCommand.fromJsonElement(null, helper.parse(json), helper);
    }

    private static void tenant(String id) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, id, id, "Africa/Kampala", null));
    }
}
