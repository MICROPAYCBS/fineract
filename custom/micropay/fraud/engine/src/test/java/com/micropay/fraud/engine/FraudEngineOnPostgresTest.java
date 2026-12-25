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

import static org.assertj.core.api.Assertions.assertThat;

import com.micropay.fraud.engine.event.AccountType;
import com.micropay.fraud.engine.event.TransactionEvent;
import com.micropay.fraud.engine.event.TransactionKind;
import com.micropay.fraud.engine.scoring.TransactionProcessor;
import com.micropay.fraud.engine.store.AccountOwnerRepository;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The engine's integration tests on PostgreSQL, the database it runs on. PostgreSQL refuses everything in a transaction
 * after a failed statement, which the in-memory database of the other tests does not. Runs only when FRAUD_TEST_DB_URL
 * names an empty database made for this test (jdbc:postgresql://localhost:5432/fraud_engine_test): it is wiped.
 */
@EnabledIfEnvironmentVariable(named = "FRAUD_TEST_DB_URL", matches = "jdbc:postgresql:.+test.*")
@SpringBootTest(properties = { "spring.config.name=" + FraudEngineApplication.CONFIG_NAME, "spring.datasource.url=${FRAUD_TEST_DB_URL}",
        "spring.datasource.username=${FRAUD_TEST_DB_USERNAME:postgres}", "spring.datasource.password=${FRAUD_TEST_DB_PASSWORD:postgres}",
        "fraud.kafka.enabled=false", "fraud.api.key=test-key", "fraud.anomaly.min-training-samples=100000",
        "fraud.watchlist.enabled=false" })
class FraudEngineOnPostgresTest extends FraudEngineIntegrationTest {

    private static final Instant AT = Instant.parse("2026-10-20T09:00:00Z");

    @Autowired
    private TransactionProcessor processor;
    @Autowired
    private AccountOwnerRepository owners;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void everyTransferOfAnAccountIsScored() {
        // A transfer names the client each time, so the owner is already known from the second one on
        assertThat(processor.process(transferOut(AT))).isPresent();
        assertThat(processor.process(transferOut(AT.plusSeconds(60)))).isPresent();

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM fe_transaction WHERE account_id = 71", Integer.class)).isEqualTo(2);
        assertThat(owners.findClientId(TestEvents.TENANT, AccountType.SAVINGS, 71L)).contains(710L);
    }

    @Test
    void anEventDeliveredTwiceIsSkippedWithoutAnError() {
        final TransactionEvent event = transferOut(AT);
        assertThat(processor.process(event)).isPresent();
        assertThat(processor.process(event)).isEmpty();
    }

    private static TransactionEvent transferOut(Instant at) {
        return TestEvents.savings(TransactionKind.WITHDRAWAL, 71L, 710L, 50_000, at);
    }
}
