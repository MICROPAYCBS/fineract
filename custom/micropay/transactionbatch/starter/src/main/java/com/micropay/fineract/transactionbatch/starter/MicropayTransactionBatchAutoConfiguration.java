/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.transactionbatch.starter;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.PropertySource;

/**
 * Wires the Micropay transaction batch module into Fineract. Batch posting calls the existing savings GL substitution
 * and journal-entry paths, so no upstream service is replaced.
 */
@AutoConfiguration
@ComponentScan(basePackages = { "org.apache.fineract.transactionbatch" })
@PropertySource("classpath:micropay-transactionbatch.properties")
public class MicropayTransactionBatchAutoConfiguration {}
