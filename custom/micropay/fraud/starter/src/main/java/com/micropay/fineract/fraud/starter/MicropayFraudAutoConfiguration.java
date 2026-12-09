/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.fraud.starter;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.PropertySource;

/**
 * Registers the Micropay fraud detection module: fraud holds and the external events the fraud scoring service
 * consumes.
 */
@AutoConfiguration
@ComponentScan(basePackages = { "org.apache.fineract.fraud", "com.micropay.fineract.fraud" })
@PropertySource("classpath:micropay-fraud.properties")
public class MicropayFraudAutoConfiguration {}
