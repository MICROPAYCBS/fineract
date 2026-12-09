/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.infrastructure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * Registers the Micropay replacements of Fineract's Infrastructure services. They are plain {@code @Service} beans, so
 * the upstream {@code @ConditionalOnMissingBean} factories back off and the Micropay implementation is used instead.
 */
@AutoConfiguration
@ComponentScan(basePackages = { "com.micropay.fineract.infrastructure" })
public class MicropayInfrastructureServiceAutoConfiguration {}
