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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertyResolver;
import org.springframework.stereotype.Component;

/**
 * Refuses to start a production server that still carries development defaults.
 *
 * <p>
 * Turned on by {@code micropay.production=true} (environment {@code MICROPAY_PRODUCTION=true}); otherwise it does
 * nothing, so local and demo servers keep working. The defaults checked here mirror
 * {@code fineract-provider/src/main/resources/application.properties}; when a check fails, set the named environment
 * variable. Problems name the setting, never its value.
 */
@Component
public class MicropayProductionConfigGuard implements InitializingBean {

    static final String PRODUCTION_PROPERTY = "micropay.production";

    private final Environment environment;

    public MicropayProductionConfigGuard(final Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        final List<String> problems = problems(environment);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("[security] MICROPAY_PRODUCTION=true but the configuration is not fit for production:\n  - "
                    + String.join("\n  - ", problems));
        }
    }

    static List<String> problems(final PropertyResolver env) {
        final List<String> problems = new ArrayList<>();
        if (!env.getProperty(PRODUCTION_PROPERTY, Boolean.class, false)) {
            return problems;
        }

        if (!env.getProperty("fineract.security.2fa.enabled", Boolean.class, false)) {
            problems.add("Two-factor sign-in is off: set FINERACT_SECURITY_2FA_ENABLED=true");
        }

        final boolean corsEnabled = env.getProperty("fineract.security.cors.enabled", Boolean.class, true);
        final boolean corsCredentials = env.getProperty("fineract.security.cors.allow-credentials", Boolean.class, true);
        final String corsOrigins = env.getProperty("fineract.security.cors.allowed-origin-patterns", "*");
        if (corsEnabled && corsCredentials && listContains(corsOrigins, "*")) {
            problems.add("CORS allows any origin with credentials: set FINERACT_SECURITY_CORS_ENABLED=false (the web tier calls"
                    + " server to server) or list exact origins in FINERACT_SECURITY_CORS_ALLOWED_ORIGIN_PATTERNS");
        }

        if (env.getProperty("springdoc.api-docs.enabled", Boolean.class, true)
                || env.getProperty("springdoc.swagger-ui.enabled", Boolean.class, true)) {
            problems.add("API docs or Swagger UI are on: set SPRINGDOC_API_DOCS_ENABLED=false and SPRINGDOC_SWAGGER_UI_ENABLED=false");
        }

        // A separate management port can stay internal (firewalled), so only the shared port is restricted
        if (env.getProperty("management.server.port") == null) {
            final String exposed = env.getProperty("management.endpoints.web.exposure.include", "health,info,prometheus");
            final boolean onlyHealth = Arrays.stream(exposed.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                    .allMatch("health"::equals);
            if (!onlyHealth) {
                problems.add(
                        "Actuator exposes more than health on the public port: set FINERACT_MANAGEMENT_ENDPOINT_WEB_EXPOSURE_INCLUDE=health,"
                                + " or move management to an internal port with MANAGEMENT_SERVER_PORT");
            }
        }

        if (env.getProperty("server.ssl.enabled", Boolean.class, true)) {
            if ("classpath:keystore.jks".equals(env.getProperty("server.ssl.key-store", "classpath:keystore.jks"))) {
                problems.add("TLS uses the bundled self-signed keystore: set FINERACT_SERVER_SSL_KEY_STORE"
                        + " (or terminate TLS at the reverse proxy and set FINERACT_SERVER_SSL_ENABLED=false)");
            }
            if ("openmf".equals(env.getProperty("server.ssl.key-store-password", "openmf"))) {
                problems.add("Keystore password is the default: set FINERACT_SERVER_SSL_KEY_STORE_PASSWORD");
            }
        }

        rejectDefault(env, problems, "fineract.tenant.password", "postgres", "FINERACT_DEFAULT_TENANTDB_PWD");
        rejectDefault(env, problems, "spring.datasource.hikari.password", "postgres", "FINERACT_HIKARI_PASSWORD");
        rejectDefault(env, problems, "fineract.tenant.master-password", "fineract", "FINERACT_DEFAULT_TENANTDB_MASTER_PASSWORD");
        rejectDefault(env, problems, "fineract.database.defaultMasterPassword", "fineract", "FINERACT_DEFAULT_MASTER_PASSWORD");

        return problems;
    }

    private static void rejectDefault(final PropertyResolver env, final List<String> problems, final String key, final String defaultValue,
            final String variable) {
        final String value = env.getProperty(key, defaultValue);
        if (value.isBlank() || defaultValue.equals(value)) {
            problems.add("Default or empty secret for " + key + ": set " + variable);
        }
    }

    private static boolean listContains(final String commaSeparated, final String wanted) {
        return Arrays.stream(commaSeparated.split(",")).map(s -> s.trim().toLowerCase(Locale.ROOT)).anyMatch(wanted::equals);
    }
}
