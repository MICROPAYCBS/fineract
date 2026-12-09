/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.platform.starter;

import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/**
 * Micropay defaults for Fineract properties whose upstream default does not fit a Micropay deployment. The property
 * source sits below system properties and environment variables (so {@code FINERACT_DEFAULT_TENANTDB_TIMEZONE} still
 * wins) but above {@code application.properties}, which keeps the upstream file untouched.
 */
public class MicropayDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final String PROPERTY_SOURCE_NAME = "micropayDefaults";

    @Override
    public void postProcessEnvironment(final ConfigurableEnvironment environment, final SpringApplication application) {
        if (environment.getPropertySources().contains(PROPERTY_SOURCE_NAME)) {
            return;
        }
        final MapPropertySource defaults = new MapPropertySource(PROPERTY_SOURCE_NAME,
                Map.of("fineract.tenant.timezone", "${FINERACT_DEFAULT_TENANTDB_TIMEZONE:Africa/Kampala}"));
        if (environment.getPropertySources().contains(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)) {
            environment.getPropertySources().addAfter(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, defaults);
        } else {
            environment.getPropertySources().addFirst(defaults);
        }
    }
}
