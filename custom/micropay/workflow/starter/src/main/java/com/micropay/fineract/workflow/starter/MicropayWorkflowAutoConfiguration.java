/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.workflow.starter;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.PropertySource;

/**
 * Wires the Micropay approval workflow module (configurable maker-checker stages) into Fineract. The module plugs into
 * the command pipeline through the {@code ApprovalWorkflowHook} seam in fineract-core.
 */
@AutoConfiguration
@ComponentScan(basePackages = { "org.apache.fineract.workflow", "com.micropay.fineract.workflow" })
@PropertySource("classpath:micropay-workflow.properties")
public class MicropayWorkflowAutoConfiguration {}
