/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.micropay.fraud.engine.config.FraudEngineProperties;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiKeyFilterTest {

    /** Without a configured key nobody gets in, not even with an empty one. */
    @ParameterizedTest
    @CsvSource(emptyValue = "", nullValues = "none", value = { "secret, secret, /api/v1/alerts, true",
            "secret, wrong, /api/v1/alerts, false", "secret, none, /api/v1/alerts, false", "'', '', /api/v1/alerts, false",
            "' ', ' ', /api/v1/alerts, false", "'', anything, /api/v1/alerts, false", "secret, none, /actuator/health, true" })
    void onlyTheConfiguredKeyOpensTheApi(String configured, String given, String path, boolean open) throws ServletException, IOException {
        final ApiKeyFilter filter = new ApiKeyFilter(new Binder(new MapConfigurationPropertySource(Map.of("fraud.api.key", configured)))
                .bindOrCreate("fraud", FraudEngineProperties.class));
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        if (given != null) {
            request.addHeader(ApiKeyFilter.HEADER, given);
        }
        final MockHttpServletResponse response = new MockHttpServletResponse();
        final MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest() != null).isEqualTo(open);
        assertThat(response.getStatus()).isEqualTo(open ? 200 : 401);
    }
}
