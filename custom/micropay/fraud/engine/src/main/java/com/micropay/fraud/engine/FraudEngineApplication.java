/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine;

import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Fraud scoring engine: reads Fineract's external events from Kafka, scores every transaction with rules and an anomaly
 * model, and keeps alerts for the fraud dashboard.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class FraudEngineApplication {

    // Own config name, so this jar never picks up or shadows Fineract's application.properties
    public static final String CONFIG_NAME = "fraud-engine";

    protected FraudEngineApplication() {}

    public static void main(String[] args) {
        final SpringApplication application = new SpringApplication(FraudEngineApplication.class);
        application.setDefaultProperties(Map.of("spring.config.name", CONFIG_NAME));
        application.run(args);
    }
}
