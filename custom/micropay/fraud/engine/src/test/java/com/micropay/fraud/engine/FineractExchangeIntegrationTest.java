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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.micropay.fraud.engine.alert.AlertFilter;
import com.micropay.fraud.engine.alert.AlertRepository;
import com.micropay.fraud.engine.alert.AlertStatus;
import com.micropay.fraud.engine.alert.AlertUpdate;
import com.micropay.fraud.engine.alert.AlertVerdict;
import com.micropay.fraud.engine.api.ApiKeyFilter;
import com.micropay.fraud.engine.event.TransactionKind;
import com.micropay.fraud.engine.fineract.FakeFineract;
import com.micropay.fraud.engine.fineract.FakeFineract.Answer;
import com.micropay.fraud.engine.fineract.FakeFineract.Call;
import com.micropay.fraud.engine.privacy.ClientPrivacyService;
import com.micropay.fraud.engine.risktier.RiskTierSync;
import com.micropay.fraud.engine.ruleset.RuleSetSync;
import com.micropay.fraud.engine.scoring.TransactionProcessor;
import com.micropay.fraud.engine.store.ClientProfileRepository;
import com.micropay.fraud.engine.watchlist.WatchlistRefresher;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * What the engine exchanges with Fineract, against a stand-in for its API: client copies, risk tiers, fraud rules and
 * holds, and the scrub of an erased customer.
 */
@DirtiesContext
@SpringBootTest(properties = { "spring.config.name=" + FraudEngineApplication.CONFIG_NAME,
        "spring.datasource.url=jdbc:h2:mem:exchange;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE",
        "spring.datasource.username=sa", "spring.datasource.password=", "fraud.kafka.enabled=false", "fraud.api.key=test-key",
        "fraud.anomaly.min-training-samples=100000", "fraud.fineract.enabled=true", "fraud.watchlist.load-on-startup=false",
        "fraud.watchlist.ofac.enabled=false", "fraud.watchlist.un.enabled=false", "fraud.watchlist.eu.enabled=false",
        "fraud.watchlist.tenants=default,second", "fraud.watchlist.auto-hold.enabled=true", "fraud.watchlist.refresh-cron=-",
        "fraud.risk-tiers.sync-interval-ms=86400000", "fraud.rule-sets.initial-delay-ms=86400000", "fraud.auto-hold.enabled=true",
        "fraud.auto-hold.min-score=40" })
class FineractExchangeIntegrationTest {

    private static final FakeFineract FINERACT = new FakeFineract();
    private static final Path LIST = tempFile();
    private static final Instant NIGHT = Instant.parse("2026-09-30T22:00:00Z");

    @Autowired
    private TransactionProcessor processor;
    @Autowired
    private WatchlistRefresher refresher;
    @Autowired
    private RiskTierSync riskTiers;
    @Autowired
    private RuleSetSync ruleSets;
    @Autowired
    private ClientProfileRepository clients;
    @Autowired
    private AlertRepository alerts;
    @Autowired
    private com.micropay.fraud.engine.alert.AlertService alertService;
    @Autowired
    private ClientPrivacyService privacy;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private WebApplicationContext context;
    @Autowired
    private ApiKeyFilter apiKeyFilter;

    private MockMvc mvc;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("fraud.fineract.base-url", FINERACT::url);
        registry.add("fraud.watchlist.files.LOCAL", LIST::toString);
    }

    @AfterAll
    static void stop() {
        FINERACT.close();
    }

    @BeforeEach
    void setUp() throws IOException {
        for (String table : List.of("fe_alert_history", "fe_alert_reason", "fe_watchlist_match", "fe_alert", "fe_transaction",
                "fe_processed_event", "fe_account_owner", "fe_client_profile", "fe_sync_state", "fe_watchlist_name", "fe_watchlist_entry",
                "fe_watchlist_source")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        FINERACT.reset();
        Files.writeString(LIST, "uid,type,name,birth_dates\nL-1,PERSON,Brian Mugisha Okello,1985-11-20\n", StandardCharsets.UTF_8);
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(apiKeyFilter).build();
    }

    // Clients copied from Fineract

    @Test
    void theNightlyRunCopiesClientsScreensThemAndPlacesAHold() {
        FINERACT.answer(call -> {
            if (call.uri().startsWith("/fraud/holds")) {
                return Answer.ok("{\"resourceId\":900}");
            }
            return call.tenantId().equals("default")
                    ? Answer.ok(page(person(1, "Brian Mugisha", "Okello", "[1985,11,20]"), person(2, "Sarah", "Namubiru", "[1990,1,1]")))
                    : Answer.ok(page());
        });

        final WatchlistRefresher.RunSummary first = refresher.run();

        assertThat(first.clientsChanged()).isEqualTo(2);
        assertThat(first.clientsScreened()).isEqualTo(2);
        assertThat(first.alertsRaised()).isEqualTo(1);
        assertThat(alerts.find(new AlertFilter("default", null, null, null, 1L, null, null), 0, 10)).singleElement()
                .satisfies(alert -> assertThat(alert.fineractHoldId()).isEqualTo(900L));

        // nothing changed: nobody is copied or screened again
        final WatchlistRefresher.RunSummary second = refresher.run();
        assertThat(second.clientsChanged()).isZero();
        assertThat(second.clientsScreened()).isZero();
    }

    @Test
    void aDateOfBirthRemovedInFineractIsRemovedHereToo() {
        FINERACT.answer(call -> Answer.ok(call.tenantId().equals("default") ? page(person(3, "Sarah", "Namubiru", "[1990,1,1]")) : page()));
        assertThat(refresher.syncClients()).isEqualTo(1);
        FINERACT.answer(call -> Answer.ok(call.tenantId().equals("default") ? page(person(3, "Sarah", "Namubiru", "null")) : page()));

        assertThat(refresher.syncClients()).isEqualTo(1);

        assertThat(clients.findSubject("default", 3L).orElseThrow().dateOfBirth()).isNull();
        // and the client does not count as changed every night from now on
        assertThat(refresher.syncClients()).isZero();
    }

    @Test
    void everyPageOfClientsIsReadAndOneTenantsFailureDoesNotStopTheNext() {
        FINERACT.answer(call -> {
            if (call.tenantId().equals("default")) {
                return Answer.refused(500);
            }
            final int offset = call.uri().contains("offset=0&") ? 0 : 200;
            final String[] people = new String[offset == 0 ? 200 : 1];
            for (int i = 0; i < people.length; i++) {
                people[i] = person(offset + i + 1, "First" + (offset + i), "Last", "null");
            }
            return Answer.ok(page(people));
        });
        assertThat(refresher.syncClients()).isEqualTo(201);
        assertThat(clients.findSubject("second", 201L)).isPresent();
    }

    // Risk tiers

    @Test
    void alertCountsAreReportedAndTheTierKept() {
        FINERACT.answer(FineractExchangeIntegrationTest::tierHigh);
        alertFor(40L);

        riskTiers.run();

        assertThat(signals()).singleElement().satisfies(call -> assertThat(call.body())
                .isEqualTo("{\"clientId\":40,\"openAlerts\":1,\"confirmedAlerts\":0,\"openWatchlistMatches\":0}"));
        assertThat(clients.findRiskTier("default", 40L)).contains("HIGH");

        // the same counts are not sent again, a verdict sends them
        FINERACT.reset();
        FINERACT.answer(FineractExchangeIntegrationTest::tierHigh);
        riskTiers.run();
        assertThat(signals()).isEmpty();
        verdict(40L);
        riskTiers.run();
        assertThat(signals()).singleElement().satisfies(call -> assertThat(call.body()).contains("\"openAlerts\":0,\"confirmedAlerts\":1"));
    }

    @Test
    void countsAreKeptWhileFineractDoesNotAcceptTheEnginesUser() {
        alertFor(41L);
        for (int refusal : new int[] { 401, 403 }) {
            FINERACT.reset();
            FINERACT.answer(call -> Answer.refused(refusal));
            riskTiers.run();
        }
        FINERACT.reset();
        FINERACT.answer(FineractExchangeIntegrationTest::tierHigh);

        riskTiers.run();

        assertThat(signals()).hasSize(1);
        assertThat(clients.findRiskTier("default", 41L)).contains("HIGH");
    }

    @Test
    void aCustomerFineractDoesNotKnowIsNotRetried() {
        alertFor(42L);
        FINERACT.answer(call -> call.method().equals("POST") ? Answer.refused(404) : Answer.ok("[]"));
        riskTiers.run();
        riskTiers.run();
        assertThat(signals()).hasSize(1);
    }

    @Test
    void oneCustomerFineractFailsOnDoesNotHoldUpTheOthers() {
        alertFor(43L);
        alertFor(44L);
        FINERACT.answer(call -> call.body().contains("\"clientId\":43,") ? Answer.refused(500) : tierHigh(call));
        riskTiers.run();
        assertThat(clients.findRiskTier("default", 44L)).contains("HIGH");
        assertThat(clients.findRiskTier("default", 43L)).isEmpty();

        FINERACT.answer(FineractExchangeIntegrationTest::tierHigh);
        riskTiers.run();
        assertThat(clients.findRiskTier("default", 43L)).contains("HIGH");
    }

    @Test
    void anAlertThatChangesWhileFineractAnswersIsReportedAtTheNextRun() {
        alertFor(45L);
        FINERACT.answer(call -> {
            if (call.method().equals("POST")) {
                verdict(45L);
            }
            return tierHigh(call);
        });
        riskTiers.run();
        FINERACT.reset();
        FINERACT.answer(FineractExchangeIntegrationTest::tierHigh);

        riskTiers.run();

        assertThat(signals()).singleElement().satisfies(call -> assertThat(call.body()).contains("\"confirmedAlerts\":1"));
    }

    @Test
    void tierChangesAreReadFromWhereTheLastRunStopped() {
        FINERACT.answer(call -> Answer.ok(call.tenantId().equals("second") && call.uri().contains("1970")
                ? "[{\"clientId\":8,\"tier\":\"VERY_HIGH\",\"changedOn\":\"2026-12-01T10:00:00Z\"}]"
                : "[]"));
        riskTiers.run();
        assertThat(clients.findRiskTier("second", 8L)).contains("VERY_HIGH");
        FINERACT.reset();
        FINERACT.answer(call -> Answer.ok("[]"));

        riskTiers.run();

        assertThat(FINERACT.calls()).filteredOn(call -> call.tenantId().equals("second")).singleElement()
                .satisfies(call -> assertThat(call.uri()).contains("changedSince=2026-12-01T10%3A00%3A00Z").contains("afterClientId=8"));
    }

    @Test
    void oneTenantsRefusalDoesNotStopTheOthersTierChanges() {
        FINERACT.answer(call -> call.tenantId().equals("default") ? Answer.refused(401)
                : Answer.ok("[{\"clientId\":9,\"tier\":\"HIGH\",\"changedOn\":\"2026-12-01T10:00:00Z\"}]"));
        riskTiers.run();
        assertThat(clients.findRiskTier("second", 9L)).contains("HIGH");
    }

    // Fraud rules

    @Test
    void theRulesAreReadPerTenantAndAFailedReadShowsInTheStatus() throws Exception {
        final String rules = "{\"current\":{\"versionNo\":7,\"effectiveFrom\":\"2026-01-01T00:00Z\",\"settings\":" + seededSettings()
                + "},\"next\":null}";
        FINERACT.answer(call -> call.tenantId().equals("second") ? Answer.ok(rules) : Answer.ok(""));

        ruleSets.run();

        mvc.perform(get("/api/v1/rules/status").header(ApiKeyFilter.HEADER, "test-key")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("\"tenantId\":\"second\",\"source\":\"FINERACT\",\"versionNo\":7")))
                .andExpect(content().string(Matchers.containsString("Fineract sent no fraud rules")));
        mvc.perform(get("/api/v1/rules/status?tenantId=default").header(ApiKeyFilter.HEADER, "test-key")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.not(Matchers.containsString("second"))));

        // a failed read keeps the version in use
        FINERACT.answer(call -> Answer.refused(503));
        mvc.perform(post("/api/v1/rules/refresh?tenantId=second").header(ApiKeyFilter.HEADER, "test-key")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("\"versionNo\":7")))
                .andExpect(content().string(Matchers.containsString("503")));
        assertThat(jdbcTemplate.queryForObject("SELECT payload FROM fe_rule_set_cache WHERE tenant_id = 'second'", String.class))
                .isEqualTo(rules);
    }

    // Holds on accounts

    @Test
    void aHighScoreHoldsTheAccountAndARefusedHoldLeavesTheAlert() {
        FINERACT.answer(call -> Answer.ok("{\"resourceId\":77}"));
        alertFor(50L);
        assertThat(FINERACT.calls()).filteredOn(call -> call.uri().equals("/fraud/holds")).singleElement()
                .satisfies(call -> assertThat(call.body()).contains("\"entityType\":\"SAVINGS_ACCOUNT\",\"entityId\":50,"));
        assertThat(alerts.find(new AlertFilter("default", null, null, null, 50L, null, null), 0, 10)).singleElement()
                .satisfies(alert -> assertThat(alert.fineractHoldId()).isEqualTo(77L));

        FINERACT.answer(call -> Answer.refused(403));
        alertFor(51L);
        assertThat(alerts.find(new AlertFilter("default", null, null, null, 51L, null, null), 0, 10)).singleElement()
                .satisfies(alert -> assertThat(alert.fineractHoldId()).isNull());
    }

    // Erasure

    @Test
    void theScrubTakesTheCustomersNameAndNotesOutAndLeavesOthersAlone() throws Exception {
        FINERACT.answer(call -> Answer.ok(call.tenantId().equals("default")
                ? page(person(60, "Brian Mugisha", "Okello", "[1985,11,20]"), person(61, "Brian Mugisha", "Okello", "[1985,11,20]"))
                : page()));
        refresher.run();
        final Long alertId = alerts.find(new AlertFilter("default", null, null, null, 60L, null, null), 0, 1).get(0).id();
        final Long otherId = alerts.find(new AlertFilter("default", null, null, null, 61L, null, null), 0, 1).get(0).id();
        for (Long id : List.of(alertId, otherId)) {
            alertService.update(id, new AlertUpdate(AlertStatus.IN_REVIEW, null, null, "Spoke to Brian", "jane"));
        }
        mvc.perform(get("/api/v1/privacy/clients/60/alerts").header(ApiKeyFilter.HEADER, "test-key")).andExpect(status().isOk())
                .andExpect(content().string("{\"clientId\":60,\"openAlerts\":1,\"openWatchlistAlerts\":1}"));
        assertThat(privacy.openAlerts("second", 60L).openAlerts()).isZero();
        mvc.perform(post("/api/v1/privacy/clients/60/scrub")).andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/privacy/clients/60/scrub").header(ApiKeyFilter.HEADER, "test-key")).andExpect(status().isOk())
                .andExpect(content().string(Matchers
                        .containsString("\"profiles\":1,\"watchlistMatches\":1,\"alertNotes\":1,\"historyNotes\":1,\"reasons\":1,")));

        final var alert = alerts.findById(alertId).orElseThrow();
        assertThat(alert.note()).isNull();
        assertThat(alert.history()).allSatisfy(entry -> assertThat(entry.note()).isNull());
        assertThat(alert.watchlistMatches()).allSatisfy(match -> assertThat(match.clientName()).isEqualTo("Erased client 60"));
        assertThat(alert.reasons())
                .allSatisfy(reason -> assertThat(reason.detail()).startsWith("'Erased client 60' matches LOCAL entry L-1"));
        assertThat(clients.findSubject("default", 60L)).hasValueSatisfying(subject -> {
            assertThat(subject.name()).isEqualTo("Erased client 60");
            assertThat(subject.dateOfBirth()).isNull();
        });
        final var other = alerts.findById(otherId).orElseThrow();
        assertThat(other.note()).isEqualTo("Spoke to Brian");
        assertThat(other.watchlistMatches()).allSatisfy(match -> assertThat(match.clientName()).isEqualTo("Brian Mugisha Okello"));
        assertThat(clients.findSubject("default", 61L))
                .hasValueSatisfying(s -> assertThat(s.dateOfBirth()).isEqualTo(LocalDate.of(1985, 11, 20)));

        // again: nothing left to clear
        assertThat(privacy.scrub("default", 60L)).satisfies(result -> {
            assertThat(result.alertNotes()).isZero();
            assertThat(result.reasons()).isZero();
        });
    }

    /** A first large withdrawal at night, from an account with the client's number. */
    private void alertFor(long clientId) {
        processor.process(TestEvents.savings(TransactionKind.WITHDRAWAL, clientId, clientId, 60_000_000, NIGHT));
    }

    private void verdict(long clientId) {
        final Long id = alerts.find(new AlertFilter("default", null, null, null, clientId, null, null), 0, 1).get(0).id();
        alertService.update(id, new AlertUpdate(null, AlertVerdict.FRAUD, null, null, "jane"));
    }

    private static Answer tierHigh(Call call) {
        return call.method().equals("POST") ? Answer.ok("{\"changes\":{\"effectiveTier\":\"HIGH\"}}") : Answer.ok("[]");
    }

    private static List<Call> signals() {
        return FINERACT.calls().stream().filter(call -> call.uri().equals("/fraud/riskscore/signals")).toList();
    }

    private static String person(long id, String first, String last, String birth) {
        return "{\"id\":" + id + ",\"firstname\":\"" + first + "\",\"lastname\":\"" + last + "\",\"dateOfBirth\":" + birth
                + ",\"legalForm\":{\"id\":1},\"officeId\":1}";
    }

    private static String page(String... clients) {
        return "{\"pageItems\":[" + String.join(",", clients) + "]}";
    }

    private static String seededSettings() throws IOException {
        final Matcher seed = Pattern.compile("name=\"settings\" value='([^']+)'").matcher(Files.readString(
                Path.of("..", "starter", "src", "main", "resources", "db", "custom-changelog", "micropay_fraud_0008_fraud_rule_sets.xml"),
                StandardCharsets.UTF_8));
        assertThat(seed.find()).isTrue();
        return seed.group(1);
    }

    private static Path tempFile() {
        try {
            final Path file = Files.createTempFile("exchange-watchlist", ".csv");
            file.toFile().deleteOnExit();
            return file;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
