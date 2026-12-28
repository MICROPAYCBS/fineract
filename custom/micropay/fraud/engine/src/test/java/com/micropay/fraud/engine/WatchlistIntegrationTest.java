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
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.micropay.fraud.engine.alert.AlertData;
import com.micropay.fraud.engine.alert.AlertFilter;
import com.micropay.fraud.engine.alert.AlertRepository;
import com.micropay.fraud.engine.alert.AlertSort;
import com.micropay.fraud.engine.alert.AlertStatus;
import com.micropay.fraud.engine.alert.AlertType;
import com.micropay.fraud.engine.alert.AlertVerdict;
import com.micropay.fraud.engine.api.ApiKeyFilter;
import com.micropay.fraud.engine.event.ClientEvent;
import com.micropay.fraud.engine.event.PartyType;
import com.micropay.fraud.engine.ruleset.RuleSetProvider;
import com.micropay.fraud.engine.scoring.Severity;
import com.micropay.fraud.engine.scoring.TransactionProcessor;
import com.micropay.fraud.engine.stats.AlertStats;
import com.micropay.fraud.engine.stats.StatsRepository;
import com.micropay.fraud.engine.watchlist.RefreshResult;
import com.micropay.fraud.engine.watchlist.WatchlistRefresher;
import com.micropay.fraud.engine.watchlist.WatchlistService;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = { "spring.config.name=" + FraudEngineApplication.CONFIG_NAME,
        "spring.datasource.url=jdbc:h2:mem:watchlist;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa", "spring.datasource.password=", "fraud.kafka.enabled=false", "fraud.api.key=test-key",
        "fraud.watchlist.load-on-startup=false" })
class WatchlistIntegrationTest {

    private static final String LOCAL_CSV_HEADER = "uid,type,name,aliases,birth_dates,programs\n";
    private static final String LOCAL_CSV = LOCAL_CSV_HEADER + "L-1,PERSON,\"Okello, Brian Mugisha\",Brian Okello,1985-11-20,Internal\n";
    private static final Path LOCAL_FILE = tempFile();

    @Autowired
    private TransactionProcessor processor;
    @Autowired
    private WatchlistRefresher refresher;
    @Autowired
    private WatchlistService watchlist;
    @Autowired
    private RuleSetProvider ruleSets;
    @Autowired
    private AlertRepository alerts;
    @Autowired
    private StatsRepository stats;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private WebApplicationContext context;
    @Autowired
    private ApiKeyFilter apiKeyFilter;

    private MockMvc mvc;

    @DynamicPropertySource
    static void lists(DynamicPropertyRegistry registry) {
        registry.add("fraud.watchlist.ofac.url", () -> resource("ofac-sdn.xml"));
        registry.add("fraud.watchlist.un.url", () -> resource("un-consolidated.xml"));
        registry.add("fraud.watchlist.eu.url", () -> resource("eu-consolidated.xml"));
        registry.add("fraud.watchlist.files.LOCAL", LOCAL_FILE::toString);
    }

    @BeforeEach
    void setUp() throws IOException {
        useRules("default", 85, true);
        jdbcTemplate.update("DELETE FROM fe_watchlist_match");
        jdbcTemplate.update("DELETE FROM fe_alert_reason");
        jdbcTemplate.update("DELETE FROM fe_alert_history");
        jdbcTemplate.update("DELETE FROM fe_alert");
        jdbcTemplate.update("DELETE FROM fe_client_profile");
        jdbcTemplate.update("DELETE FROM fe_processed_event");
        jdbcTemplate.update("DELETE FROM fe_watchlist_name");
        jdbcTemplate.update("DELETE FROM fe_watchlist_entry");
        jdbcTemplate.update("DELETE FROM fe_watchlist_source");
        Files.writeString(LOCAL_FILE, LOCAL_CSV, StandardCharsets.UTF_8);
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(apiKeyFilter).build();
    }

    @Test
    void refreshLoadsEveryListAndSkipsUnchangedOnes() {
        assertThat(refresher.refreshLists()).extracting(RefreshResult::source, RefreshResult::outcome).containsExactlyInAnyOrder(
                tuple("OFAC", RefreshResult.Outcome.LOADED), tuple("UN", RefreshResult.Outcome.LOADED),
                tuple("EU", RefreshResult.Outcome.LOADED), tuple("LOCAL", RefreshResult.Outcome.LOADED));
        assertThat(watchlist.index().entryCount()).isEqualTo(3 + 2 + 2 + 1);

        assertThat(refresher.refreshLists()).extracting(RefreshResult::outcome).containsOnly(RefreshResult.Outcome.UNCHANGED);
    }

    @Test
    void aNewClientOnAListIsAlertedOnce() {
        refresher.refreshLists();

        processor.process(client("ClientCreateBusinessEvent", 501L, "Joseph", "Kony", LocalDate.of(1964, 9, 18)));
        processor.process(client("ClientActivateBusinessEvent", 501L, "Joseph", "Kony", LocalDate.of(1964, 9, 18)));

        final List<AlertData> found = alerts.find(new AlertFilter("default", AlertType.WATCHLIST, null, null, 501L, null, null), 0, 10);
        assertThat(found).hasSize(1);
        final AlertData alert = alerts.findById(found.get(0).id()).orElseThrow();
        assertThat(alert.severity()).isEqualTo(Severity.HIGH);
        assertThat(alert.riskScore()).isEqualTo(100);
        assertThat(alert.accountId()).isNull();
        assertThat(alert.reasons()).extracting(r -> r.code()).containsExactly(WatchlistService.REASON_PREFIX + "OFAC");
        assertThat(alert.watchlistMatches()).singleElement().satisfies(m -> {
            assertThat(m.entryUid()).isEqualTo("9001");
            assertThat(m.birthDateCheck()).isEqualTo("MATCH");
            assertThat(m.programs()).containsExactly("CAR", "SDGT");
        });
    }

    @Test
    void anOrdinaryClientIsNotAlerted() {
        refresher.refreshLists();
        processor.process(client("ClientCreateBusinessEvent", 502L, "Sarah", "Namubiru", LocalDate.of(1990, 1, 1)));
        assertThat(alerts.count(new AlertFilter(null, AlertType.WATCHLIST, null, null, null, null, null))).isZero();
    }

    @Test
    void aListChangeReScreensExistingClients() throws IOException {
        refresher.refreshLists();
        processor.process(client("ClientCreateBusinessEvent", 503L, "Peter", "Kato Wasswa", null));
        assertThat(alerts.count(new AlertFilter(null, AlertType.WATCHLIST, null, null, 503L, null, null))).isZero();

        Files.writeString(LOCAL_FILE, LOCAL_CSV + "L-3,PERSON,Peter Wasswa Kato,,,Internal\n", StandardCharsets.UTF_8);
        final WatchlistRefresher.RunSummary summary = refresher.run();

        assertThat(summary.alertsRaised()).isEqualTo(1);
        assertThat(alerts.count(new AlertFilter(null, AlertType.WATCHLIST, null, null, 503L, null, null))).isEqualTo(1);
        // Nothing changed, so the next run screens nobody
        assertThat(refresher.run().clientsScreened()).isZero();
    }

    @Test
    void aLowerMatchLevelReScreensOnlyThatTenantsExistingClients() throws IOException {
        useRules("default", 100, true);
        useRules("second", 100, true);
        refresher.refreshLists();
        // Scores below 100: the date of birth differs
        processor.process(tenantClient("default", 510L, "Brian", "Okello", LocalDate.of(1960, 1, 1)));
        processor.process(tenantClient("second", 510L, "Brian", "Okello", LocalDate.of(1960, 1, 1)));
        processor.process(tenantClient("default", 511L, "Sarah", "Namubiru", LocalDate.of(1990, 1, 1)));
        assertThat(refresher.run().clientsScreened()).isZero();
        assertThat(watchlistAlerts("default")).isZero();

        useRules("default", 60, true);
        final WatchlistRefresher.RunSummary summary = refresher.run();

        assertThat(summary.lists()).extracting(RefreshResult::outcome).containsOnly(RefreshResult.Outcome.UNCHANGED);
        assertThat(summary.clientsScreened()).isEqualTo(2);
        assertThat(summary.alertsRaised()).isEqualTo(1);
        assertThat(watchlistAlerts("default")).isEqualTo(1);
        assertThat(watchlistAlerts("second")).isZero();
        assertThat(refresher.run().clientsScreened()).isZero();

        // Another change screens again, but a match already alerted stays one alert
        useRules("default", 61, true);
        assertThat(refresher.run().clientsScreened()).isEqualTo(2);
        assertThat(watchlistAlerts("default")).isEqualTo(1);
    }

    @Test
    void aListSwitchedOnReScreensExistingClients() throws IOException {
        useRules("default", 85, false);
        refresher.refreshLists();
        processor.process(tenantClient("default", 512L, "Joseph", "Kony", LocalDate.of(1964, 9, 18)));
        assertThat(watchlistAlerts("default")).isZero();

        useRules("default", 85, true);
        final WatchlistRefresher.RunSummary summary = refresher.run();

        assertThat(summary.clientsScreened()).isEqualTo(1);
        assertThat(summary.alertsRaised()).isEqualTo(1);
        assertThat(watchlistAlerts("default")).isEqualTo(1);
    }

    @Test
    void aRuleChangeThatDoesNotConcernScreeningScreensNobody() throws IOException {
        useRules("default", 85, true);
        refresher.refreshLists();
        processor.process(tenantClient("default", 513L, "Sarah", "Namubiru", LocalDate.of(1990, 1, 1)));

        accept("default", seededSettings().replace("\"threshold\":40", "\"threshold\":30"));

        assertThat(refresher.run().clientsScreened()).isZero();
    }

    @Test
    void aBrokenDownloadKeepsTheStoredList() throws IOException {
        refresher.refreshLists();
        Files.writeString(LOCAL_FILE, LOCAL_CSV_HEADER, StandardCharsets.UTF_8);

        assertThat(refresher.refreshLists()).filteredOn(r -> r.source().equals("LOCAL")).singleElement()
                .satisfies(r -> assertThat(r.outcome()).isEqualTo(RefreshResult.Outcome.FAILED));
        assertThat(watchlist.index().entryCount()).isEqualTo(8);
    }

    @Test
    void apiChecksNamesAndShowsListStatus() throws Exception {
        refresher.refreshLists();

        mvc.perform(post("/api/v1/watchlist/check").header(ApiKeyFilter.HEADER, "test-key").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Amina Hassan Abdi\",\"dateOfBirth\":\"1979-03-02\",\"partyType\":\"PERSON\"}"))
                .andExpect(status().isOk()).andExpect(content().string(Matchers.containsString("\"entryUid\":\"QDi.900\"")));
        mvc.perform(post("/api/v1/watchlist/check").header(ApiKeyFilter.HEADER, "test-key").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\"}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/watchlist/sources").header(ApiKeyFilter.HEADER, "test-key")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("\"source\":\"OFAC\"")))
                .andExpect(content().string(Matchers.containsString("\"entries\":8")));
        mvc.perform(get("/api/v1/watchlist/sources")).andExpect(status().isUnauthorized());

        processor.process(client("ClientCreateBusinessEvent", 504L, "Brian", "Okello", LocalDate.of(1985, 11, 20)));
        mvc.perform(get("/api/v1/alerts?type=WATCHLIST").header(ApiKeyFilter.HEADER, "test-key")).andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("\"total\":1")));
    }

    private long watchlistAlerts(String tenant) {
        return alerts.count(new AlertFilter(tenant, AlertType.WATCHLIST, null, null, null, null, null));
    }

    private void useRules(String tenant, int matchThreshold, boolean ofac) throws IOException {
        final String settings = seededSettings().replace("\"matchThreshold\":85", "\"matchThreshold\":" + matchThreshold)
                .replace("\"OFAC\":true", "\"OFAC\":" + ofac);
        assertThat(settings).contains("\"matchThreshold\":" + matchThreshold, "\"OFAC\":" + ofac);
        accept(tenant, settings);
    }

    private void accept(String tenant, String settings) {
        ruleSets.accept(tenant,
                "{\"current\":{\"versionNo\":2,\"effectiveFrom\":\"2026-01-01T00:00Z\",\"settings\":" + settings + "},\"next\":null}");
    }

    /** The rules of version 1 as Fineract seeds them. */
    private static String seededSettings() throws IOException {
        final Path file = Path.of("..", "starter", "src", "main", "resources", "db", "custom-changelog",
                "micropay_fraud_0008_fraud_rule_sets.xml");
        final Matcher seed = Pattern.compile("name=\"settings\" value='([^']+)'").matcher(Files.readString(file, StandardCharsets.UTF_8));
        assertThat(seed.find()).isTrue();
        return seed.group(1);
    }

    private static ClientEvent tenantClient(String tenant, Long clientId, String first, String last, LocalDate dob) {
        return new ClientEvent(tenant, UUID.randomUUID().toString(), "ClientCreateBusinessEvent", clientId, LocalDate.of(2026, 10, 1), 1L,
                first + " " + last, first + " " + last, dob, PartyType.PERSON);
    }

    private static ClientEvent client(String type, Long clientId, String first, String last, LocalDate dob) {
        return new ClientEvent(TestEvents.TENANT, UUID.randomUUID().toString(), type, clientId, LocalDate.of(2026, 10, 1), 1L,
                first + " " + last, first + " " + last, dob, PartyType.PERSON);
    }

    private static String resource(String name) {
        try {
            return Path.of(WatchlistIntegrationTest.class.getResource("/watchlist/" + name).toURI()).toString();
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Path tempFile() {
        try {
            final Path file = Files.createTempFile("local-watchlist", ".csv");
            file.toFile().deleteOnExit();
            return file;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void theQueueIsFilteredByPersonAndTimeAndSortedByAge() {
        refresher.refreshLists();
        processor.process(client("ClientCreateBusinessEvent", 601L, "Joseph", "Kony", LocalDate.of(1964, 9, 18)));
        processor.process(client("ClientCreateBusinessEvent", 602L, "Brian", "Okello", LocalDate.of(1985, 11, 20)));
        final List<AlertData> newest = alerts.find(new AlertFilter(null, null, null, null, null, null, null), AlertSort.NEWEST, 0, 10);
        assertThat(newest).extracting(AlertData::clientId).containsExactly(602L, 601L);
        final Long id = newest.get(0).id();
        alerts.update(id, AlertStatus.CLOSED, AlertVerdict.NOT_FRAUD, "amina", "another person", "amina", Instant.now());

        final Instant hourAgo = Instant.now().minusSeconds(3600);
        assertThat(found(new AlertFilter(null, null, null, null, null, null, null, "amina"))).containsExactly(602L);
        assertThat(found(new AlertFilter(null, null, AlertStatus.CLOSED, Severity.HIGH, null, null, null))).containsExactly(602L);
        assertThat(found(new AlertFilter(null, null, null, null, null, hourAgo, null))).hasSize(2);
        assertThat(found(new AlertFilter(null, null, null, null, null, null, hourAgo))).isEmpty();
        assertThat(alerts.findById(id).orElseThrow().verdict()).isEqualTo(AlertVerdict.NOT_FRAUD);

        final AlertStats all = stats.stats(null, null, null);
        assertThat(all.total()).isEqualTo(2);
        assertThat(all.open().total()).isEqualTo(1);
        assertThat(all.byVerdict()).containsEntry("NOT_FRAUD", 1L).containsEntry("NONE", 1L);
        assertThat(stats.stats("default", null, hourAgo).total()).isZero();
    }

    private List<Long> found(AlertFilter filter) {
        assertThat(alerts.count(filter)).isEqualTo(alerts.find(filter, 0, 10).size());
        return alerts.find(filter, 0, 10).stream().map(AlertData::clientId).toList();
    }
}
