/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.fineract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.event.AccountType;
import com.micropay.fraud.engine.fineract.FakeFineract.Answer;
import com.micropay.fraud.engine.fineract.FakeFineract.Call;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

class FineractClientTest {

    private final FakeFineract fineract = new FakeFineract();
    private final FineractClient client = client(true, 5_000);

    @AfterEach
    void stop() {
        fineract.close();
    }

    private FineractClient client(boolean enabled, long timeoutMs) {
        return new FineractClient(new Binder(new MapConfigurationPropertySource(Map.of("fraud.fineract.enabled", String.valueOf(enabled),
                "fraud.fineract.base-url", fineract.url(), "fraud.fineract.username", "engine", "fraud.fineract.password", "sécret",
                "fraud.fineract.timeout-ms", String.valueOf(timeoutMs)))).bindOrCreate("fraud", FraudEngineProperties.class));
    }

    @Test
    void findsTheClientOfASavingsAccountAndOfALoan() {
        fineract.answer(call -> Answer.ok(call.uri().startsWith("/loans") ? "{\"clientId\":8}" : "{\"clientId\":7}"));

        assertThat(client.findClientId("bank", AccountType.SAVINGS, 12L)).contains(7L);
        assertThat(client.findClientId("bank", AccountType.LOAN, 13L)).contains(8L);

        assertThat(fineract.calls()).extracting(Call::uri).containsExactly("/savingsaccounts/12?fields=clientId",
                "/loans/13?fields=clientId");
        assertThat(fineract.calls()).allSatisfy(call -> {
            assertThat(call.tenantId()).isEqualTo("bank");
            assertThat(call.authorization())
                    .isEqualTo("Basic " + Base64.getEncoder().encodeToString("engine:sécret".getBytes(StandardCharsets.UTF_8)));
        });
    }

    @Test
    void aGroupAccountOrAFailedLookupHasNoClient() {
        fineract.answer(call -> Answer.ok("{\"groupId\":3}"));
        assertThat(client.findClientId("bank", AccountType.SAVINGS, 12L)).isEmpty();
        fineract.answer(call -> Answer.refused(500));
        assertThat(client.findClientId("bank", AccountType.SAVINGS, 12L)).isEmpty();
    }

    @Test
    @Timeout(20)
    void aFineractThatNeverAnswersDoesNotHoldUpScoring() {
        final CountDownLatch end = new CountDownLatch(1);
        fineract.answer(call -> {
            try {
                end.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return Answer.ok("{\"clientId\":7}");
        });
        final long start = System.nanoTime();
        assertThat(client(true, 300).findClientId("bank", AccountType.SAVINGS, 12L)).isEmpty();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(10));
        end.countDown();
    }

    @Test
    void placesAHoldAndReturnsItsId() {
        fineract.answer(call -> Answer.ok("{\"resourceId\":55}"));

        assertThat(client.placeHold("bank", "CLIENT", 7L, "Matches a list", "WATCHLIST", "fraud-alert-1")).contains(55L);

        assertThat(fineract.calls()).singleElement().satisfies(call -> {
            assertThat(call.method()).isEqualTo("POST");
            assertThat(call.uri()).isEqualTo("/fraud/holds");
            assertThat(call.body())
                    .isEqualTo("{\"entityType\":\"CLIENT\",\"entityId\":7,\"reason\":\"Matches a list\",\"source\":\"WATCHLIST\","
                            + "\"externalReference\":\"fraud-alert-1\"}");
        });
    }

    @Test
    void aHoldReasonIsCutToWhatFineractAccepts() {
        fineract.answer(call -> Answer.ok("{\"resourceId\":55}"));
        client.placeHold("bank", "CLIENT", 7L, "x".repeat(700), "WATCHLIST", "fraud-alert-1");
        assertThat(fineract.calls().get(0).body()).contains("\"" + "x".repeat(500) + "\"");
    }

    @Test
    void aRefusedHoldIsNotAnError() {
        fineract.answer(call -> Answer.refused(403));
        assertThat(client.placeHold("bank", "LOAN", 7L, "r", "FRAUD_ENGINE", "fraud-alert-1")).isEmpty();
    }

    @Test
    void switchedOffItCallsNothing() {
        final FineractClient off = client(false, 1_000);
        assertThat(off.findClientId("bank", AccountType.LOAN, 1L)).isEmpty();
        assertThat(off.placeHold("bank", "LOAN", 1L, "r", "FRAUD_ENGINE", "x")).isEmpty();
        assertThat(off.listClients("bank", 0, 10)).isEmpty();
        assertThat(fineract.calls()).isEmpty();
    }

    @Test
    void reportsAlertCountsAndReturnsTheTier() {
        fineract.answer(call -> Answer.ok("{\"changes\":{\"effectiveTier\":\"HIGH\",\"score\":70}}"));
        assertThat(client.reportRiskSignals("bank", 7L, 1, 2, 3)).contains("HIGH");
        assertThat(fineract.calls().get(0).body())
                .isEqualTo("{\"clientId\":7,\"openAlerts\":1,\"confirmedAlerts\":2,\"openWatchlistMatches\":3}");

        // a closed customer is not scored
        fineract.answer(call -> Answer.ok("{\"clientId\":7}"));
        assertThat(client.reportRiskSignals("bank", 7L, 0, 0, 0)).isEmpty();
        fineract.answer(call -> Answer.refused(404));
        assertThatThrownBy(() -> client.reportRiskSignals("bank", 7L, 0, 0, 0)).isInstanceOf(HttpClientErrorException.NotFound.class);
    }

    @Test
    void readsTierChangesAndSkipsRowsItCannotUse() {
        fineract.answer(
                call -> Answer.ok("[{\"clientId\":7,\"tier\":\"LOW\",\"changedOn\":\"2026-12-01T10:00:00+03:00\"},{\"tier\":\"LOW\"}]"));
        assertThat(client.riskTierChanges("bank", "2026-12-01T09:00:00+03:00", 4L, 500))
                .containsExactly(new FineractClient.RiskTierChange(7L, "LOW", "2026-12-01T10:00:00+03:00"));
        // a plus sign sent as it is would arrive as a space
        assertThat(fineract.calls().get(0).uri()).contains("changedSince=2026-12-01T09%3A00%3A00%2B03%3A00").contains("afterClientId=4");
    }

    @Test
    void readsClientsWithEitherKindOfDate() {
        fineract.answer(call -> Answer.ok("{\"pageItems\":[{\"id\":1,\"firstname\":\"Jane\",\"lastname\":\"Doe\",\"middlename\":\" \","
                + "\"dateOfBirth\":[1990,5,17],\"activationDate\":\"2026-01-02\",\"legalForm\":{\"id\":1},\"officeId\":3},"
                + "{\"id\":2,\"fullname\":\"Acme Ltd\",\"dateOfBirth\":[1990,13,40],\"activationDate\":\"soon\"},{\"displayName\":\"no id\"}]}"));

        final List<FineractClient.ClientSummary> clients = client.listClients("bank", 200, 100);

        assertThat(clients)
                .containsExactly(
                        new FineractClient.ClientSummary(1L, "Jane", null, "Doe", null, null, LocalDate.of(1990, 5, 17),
                                LocalDate.of(2026, 1, 2), 1L, 3L),
                        new FineractClient.ClientSummary(2L, null, null, null, "Acme Ltd", null, null, null, null, null));
        assertThat(fineract.calls().get(0).uri()).isEqualTo("/clients?offset=200&limit=100&orderBy=id&sortOrder=ASC");
    }

    @Test
    void anAnswerWithoutClientsIsAnEmptyPageAndAFailureIsAnError() {
        fineract.answer(call -> Answer.ok("{}"));
        assertThat(client.listClients("bank", 0, 10)).isEmpty();
        fineract.answer(call -> Answer.refused(401));
        assertThatThrownBy(() -> client.listClients("bank", 0, 10)).isInstanceOf(RestClientException.class);
    }
}
