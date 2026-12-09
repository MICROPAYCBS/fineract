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

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * Registers the Micropay platform beans (command wrapper builder, configuration service, shared helpers) that the other
 * Micropay modules build on.
 */
@AutoConfiguration
@ComponentScan(basePackages = { "com.micropay.fineract.platform" })
public class MicropayPlatformAutoConfiguration {}
