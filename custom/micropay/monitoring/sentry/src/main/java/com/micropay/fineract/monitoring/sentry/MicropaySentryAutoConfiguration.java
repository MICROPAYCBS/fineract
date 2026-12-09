/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.monitoring.sentry;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.PropertySource;

/**
 * Wires the Micropay Sentry integration: the {@code ServerExceptionReporter} implementation picked up by Fineract's
 * exception mappers, the before-send callback and startup diagnostics, plus the default {@code sentry.*} settings from
 * {@code micropay-sentry.properties}.
 */
@AutoConfiguration
@ComponentScan(basePackages = { "org.apache.fineract.infrastructure.monitoring.sentry" })
@PropertySource("classpath:micropay-sentry.properties")
public class MicropaySentryAutoConfiguration {}
