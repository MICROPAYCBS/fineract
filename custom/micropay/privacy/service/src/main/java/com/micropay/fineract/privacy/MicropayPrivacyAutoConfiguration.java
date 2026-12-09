/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.PropertySource;

/**
 * Registers the Micropay privacy controls: masking of clients' personal data for users without READ_CLIENTPII, reveals
 * with a reason, and the log of who viewed which client.
 */
@AutoConfiguration
@ComponentScan(basePackages = "com.micropay.fineract.privacy")
@PropertySource("classpath:micropay-privacy.properties")
public class MicropayPrivacyAutoConfiguration {}
