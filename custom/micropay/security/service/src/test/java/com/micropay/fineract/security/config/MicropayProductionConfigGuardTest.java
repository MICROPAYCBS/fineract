/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.security.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class MicropayProductionConfigGuardTest {

    private static StandardEnvironment env(final Map<String, Object> properties) {
        final StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
        return environment;
    }

    private static Map<String, Object> goodProduction() {
        final Map<String, Object> p = new HashMap<>();
        p.put("micropay.production", "true");
        p.put("fineract.security.2fa.enabled", "true");
        p.put("fineract.security.cors.enabled", "false");
        p.put("springdoc.api-docs.enabled", "false");
        p.put("springdoc.swagger-ui.enabled", "false");
        p.put("management.endpoints.web.exposure.include", "health");
        p.put("server.ssl.enabled", "false");
        p.put("fineract.tenant.password", "tenant-db-secret");
        p.put("spring.datasource.hikari.password", "hikari-secret");
        p.put("fineract.tenant.master-password", "master-secret");
        p.put("fineract.database.defaultMasterPassword", "encryption-secret");
        return p;
    }

    @Test
    void doesNothingOutsideProduction() {
        assertTrue(MicropayProductionConfigGuard.problems(env(Map.of())).isEmpty());
        assertDoesNotThrow(() -> new MicropayProductionConfigGuard(env(Map.of())).afterPropertiesSet());
    }

    @Test
    void acceptsAHardenedProductionConfig() {
        assertEquals(List.of(), MicropayProductionConfigGuard.problems(env(goodProduction())));
    }

    @Test
    void rejectsEveryDevelopmentDefault() {
        final List<String> problems = MicropayProductionConfigGuard.problems(env(Map.of("micropay.production", "true")));

        assertEquals(10, problems.size(), String.join("\n", problems));
        assertTrue(problems.stream().anyMatch(p -> p.contains("FINERACT_SECURITY_2FA_ENABLED")));
        assertTrue(problems.stream().anyMatch(p -> p.contains("CORS")));
        assertTrue(problems.stream().anyMatch(p -> p.contains("Swagger")));
        assertTrue(problems.stream().anyMatch(p -> p.contains("Actuator")));
        assertTrue(problems.stream().anyMatch(p -> p.contains("self-signed keystore")));
        assertTrue(problems.stream().anyMatch(p -> p.contains("FINERACT_SERVER_SSL_KEY_STORE_PASSWORD")));
        assertTrue(problems.stream().anyMatch(p -> p.contains("FINERACT_DEFAULT_MASTER_PASSWORD")));
    }

    @Test
    void failsStartupAndNeverPrintsSecretValues() {
        final Map<String, Object> p = goodProduction();
        p.put("fineract.tenant.password", "postgres");
        final IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new MicropayProductionConfigGuard(env(p)).afterPropertiesSet());

        assertTrue(error.getMessage().contains("FINERACT_DEFAULT_TENANTDB_PWD"));
        assertFalse(error.getMessage().contains("hikari-secret"));
    }

    @Test
    void allowsCorsWithExactOriginsAndActuatorOnAnInternalPort() {
        final Map<String, Object> p = goodProduction();
        p.put("fineract.security.cors.enabled", "true");
        p.put("fineract.security.cors.allowed-origin-patterns", "https://cbs.example.ug");
        p.put("management.endpoints.web.exposure.include", "health,prometheus");
        p.put("management.server.port", "9090");

        assertEquals(List.of(), MicropayProductionConfigGuard.problems(env(p)));
    }

    @ParameterizedTest
    @CsvSource({ "springdoc.swagger-ui.enabled, true, Swagger", "springdoc.api-docs.enabled, true, Swagger",
            "management.endpoints.web.exposure.include, 'health, env', Actuator",
            "fineract.database.defaultMasterPassword, ' ', FINERACT_DEFAULT_MASTER_PASSWORD",
            "fineract.security.2fa.enabled, false, FINERACT_SECURITY_2FA_ENABLED" })
    void oneBadSettingIsEnoughToRefuse(final String key, final String value, final String named) {
        final Map<String, Object> p = goodProduction();
        p.put(key, value);

        final List<String> problems = MicropayProductionConfigGuard.problems(env(p));

        assertEquals(1, problems.size(), String.join("\n", problems));
        assertTrue(problems.getFirst().contains(named));
    }

    @Test
    void acceptsAnyOriginWithoutCredentialsAnOwnCertificateAndNoActuator() {
        final Map<String, Object> p = goodProduction();
        p.put("fineract.security.cors.enabled", "true");
        p.put("fineract.security.cors.allow-credentials", "false");
        p.put("server.ssl.enabled", "true");
        p.put("server.ssl.key-store", "file:/etc/fineract/own.p12");
        p.put("server.ssl.key-store-password", "own-secret");
        p.put("management.endpoints.web.exposure.include", " , ");

        assertEquals(List.of(), MicropayProductionConfigGuard.problems(env(p)));
    }
}
