/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.core.config;

import org.apache.fineract.infrastructure.core.filters.InvalidJsonRequestFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the {@link InvalidJsonRequestFilter}.
 */
@Configuration(proxyBeanMethods = false)
public class InvalidJsonRequestFilterConfig {

    @Bean
    public InvalidJsonRequestFilter invalidJsonRequestFilter() {
        return new InvalidJsonRequestFilter();
    }
}
