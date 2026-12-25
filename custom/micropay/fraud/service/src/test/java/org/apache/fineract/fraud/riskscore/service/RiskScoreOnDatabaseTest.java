/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.service;

import static org.apache.fineract.fraud.FraudDatabase.BRANCH;
import static org.apache.fineract.fraud.FraudDatabase.CHECKER;
import static org.apache.fineract.fraud.FraudDatabase.HEAD_OFFICE;
import static org.apache.fineract.fraud.FraudDatabase.MAKER;
import static org.apache.fineract.fraud.FraudDatabase.TODAY;
import static org.apache.fineract.fraud.FraudDatabase.command;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.apache.fineract.fraud.FraudDatabase;
import org.apache.fineract.fraud.riskscore.data.ClientRiskScoreData;
import org.apache.fineract.fraud.riskscore.data.RiskClientListItem;
import org.apache.fineract.fraud.riskscore.data.RiskInputs;
import org.apache.fineract.fraud.riskscore.data.RiskLevel;
import org.apache.fineract.fraud.riskscore.data.RiskOverrideStatus;
import org.apache.fineract.fraud.riskscore.data.RiskScoreSettings;
import org.apache.fineract.fraud.riskscore.data.RiskTier;
import org.apache.fineract.fraud.riskscore.data.RiskTierChange;
import org.apache.fineract.fraud.riskscore.exception.RiskScoreNotFoundException;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

/** Risk scoring with its real SQL: what is read about a customer, the stored score, overrides, settings and lists. */
class RiskScoreOnDatabaseTest {

    private final FraudDatabase db = new FraudDatabase();
    private final RiskScoreRepository repository = new RiskScoreRepository(db.jdbc());
    private final RiskInputCollector collector = new RiskInputCollector(db.jdbc(), repository);
    private final RiskScoreReadService reader = new RiskScoreReadService(repository);
    private final AppUser user = mock(AppUser.class);
    private RiskScoreService scores;
    private RiskScoreCommandService commands;
    private RiskOverrideService overrides;
    private RiskSignalService signals;
    private RiskSettingsService settings;
    private CountryRiskService countries;
    private RiskScoreMaintenanceService maintenance;
    private Long client;

    @BeforeEach
    void setUp() {
        FraudDatabase.signIn();
        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(user);
        when(context.getAuthenticatedUserIfPresent()).thenReturn(user);
        when(user.getId()).thenReturn(MAKER);
        final RiskScoreDataValidator validator = new RiskScoreDataValidator(new FromJsonHelper());
        scores = new RiskScoreService(repository, collector, context);
        commands = new RiskScoreCommandService(context, repository, validator, scores);
        overrides = new RiskOverrideService(context, repository, validator, scores);
        signals = new RiskSignalService(context, repository, validator, scores);
        settings = new RiskSettingsService(context, repository, validator);
        countries = new CountryRiskService(context, repository, validator);
        maintenance = new RiskScoreMaintenanceService(repository, scores, context,
                new DataSourceTransactionManager(db.jdbc().getDataSource()));
        client = db.client("Brian Okello");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void everythingKnownAboutACustomerIsCollected() {
        final Long uganda = db.codeValue("COUNTRY", "Uganda");
        final Long listed = db.codeValue("COUNTRY", "Listed");
        countries.update(uganda, command("{\"riskLevel\": \"MEDIUM\"}"));
        countries.update(listed, command("{\"riskLevel\": \"HIGH\"}"));
        db.set("m_client", client, "nationality_country_id", uganda);
        address(listed, true);
        address(db.codeValue("COUNTRY", "Unlisted"), false);
        final Long industry = db.row("m_industry", Map.of("industry_name", "Finance", "risk_level", "LOW", "requires_edd", "Y",
                "expected_turnover_max", new BigDecimal("900")));
        db.set("m_client", client, "sub_industry_id",
                db.row("m_sub_industry", Map.of("industry_id", industry, "sub_industry_name", "Forex", "aml_risk_level", "MEDIUM")));
        db.set("m_client", client, "customer_class_id", db.row("m_customer_class", Map.of("class_name", "VIP", "risk_level", "High")));
        db.set("m_client", client, "legal_form_enum", 2);
        db.row("m_client_compliance_profile", Map.of("client_id", client, "is_pep", "Y", "pep_position", " Minister "));
        for (String[] owner : new String[][] { { "ACTIVE", "Y" }, { "ACTIVE", "N" }, { "INACTIVE", "Y" } }) {
            db.jdbc()
                    .update("INSERT INTO m_client_ubo (client_id, ubo_name, ownership_percentage, status, pep_flag, created_by, "
                            + "created_on_utc, last_modified_by, last_modified_on_utc) VALUES (?, 'A', 10, ?, ?, 1, NOW(), 1, NOW())",
                            client, owner[0], owner[1]);
        }
        final Long savings = db.savings(client, "UGX");
        final Long cash = db.paymentType("Cash", true);
        db.savingsTransaction(savings, 1, TODAY, "70", cash);
        db.savingsTransaction(savings, 1, TODAY.minusDays(89), "30", db.paymentType("Transfer", false));
        db.savingsTransaction(savings, 1, TODAY.minusDays(90), "1000", cash);
        db.savingsTransaction(savings, 2, TODAY, "500", cash);
        db.set("m_savings_account_transaction", db.savingsTransaction(savings, 1, TODAY, "600", cash), "is_reversed", true);

        final RiskInputs inputs = collector.collect(client, RiskScoreSettings.DEFAULTS, TODAY);

        assertThat(inputs.pep()).isTrue();
        assertThat(inputs.pepPosition()).isEqualTo("Minister");
        assertThat(inputs.pepOwners()).isEqualTo(1);
        assertThat(inputs.countryLevel()).isEqualTo(RiskLevel.HIGH);
        assertThat(inputs.countryName()).isEqualTo("Listed");
        assertThat(inputs.industryLevel()).isEqualTo(RiskLevel.MEDIUM);
        assertThat(inputs.industryName()).isEqualTo("Forex");
        assertThat(inputs.industryEdd()).isTrue();
        assertThat(inputs.expectedMonthlyTurnover()).isEqualByComparingTo("900");
        assertThat(inputs.entity()).isTrue();
        assertThat(inputs.customerClassLevel()).isEqualTo(RiskLevel.HIGH);
        assertThat(inputs.customerClassName()).isEqualTo("VIP");
        assertThat(inputs.cashCredits()).isEqualByComparingTo("70");
        assertThat(inputs.totalCredits()).isEqualByComparingTo("100");
        assertThat(inputs.activationDate()).isEqualTo(LocalDate.of(2020, 1, 1));
    }

    @Test
    void aCustomerWithNothingRecordedIsCollectedToo() {
        final RiskInputs inputs = collector.collect(client, RiskScoreSettings.DEFAULTS, TODAY);

        assertThat(inputs.pep()).isFalse();
        assertThat(inputs.countryLevel()).isEqualTo(RiskLevel.NONE);
        assertThat(inputs.industryLevel()).isEqualTo(RiskLevel.NONE);
        assertThat(inputs.customerClassLevel()).isEqualTo(RiskLevel.NONE);
        assertThat(inputs.totalCredits()).isNull();
        assertThat(inputs.blacklistEntriesInForce()).isZero();
        assertThat(inputs.openAlerts()).isZero();
    }

    @Test
    void aProhibitedIndustryIsHighWhateverItsLevel() {
        db.set("m_client", client, "sub_industry_id", db.row("m_sub_industry", Map.of("sub_industry_name", "Arms", "aml_risk_level", "LOW",
                "prohibited_flag", "Y", "expected_turnover_max", new BigDecimal("5"))));
        final RiskInputs inputs = collector.collect(client, RiskScoreSettings.DEFAULTS, TODAY);
        assertThat(inputs.industryLevel()).isEqualTo(RiskLevel.HIGH);
        assertThat(inputs.expectedMonthlyTurnover()).isEqualByComparingTo("5");
    }

    @Test
    void theScoreItsHistoryAndTheRiskProfileFollowTheAlerts() {
        final Long low = db.codeValue("CustomerRiskProfile", "Low");
        final Long veryHigh = db.codeValue("CustomerRiskProfile", "Very High");
        assertThat(reader.retrieveClient(client).scored()).isFalse();

        commands.recalculate(client, command("{}"));
        ClientRiskScoreData score = reader.retrieveClient(client);
        assertThat(score.effectiveTier()).isEqualTo("LOW");
        assertThat(score.nextReviewDate()).isEqualTo("2029-12-02");
        assertThat(score.trigger()).isEqualTo("MANUAL");
        assertThat(score.settingsVersion()).isNull();
        assertThat(repository.currentProfileId(client)).isEqualTo(low);

        // nothing changed: the score is saved again, with no line in the history
        commands.recalculate(client, command("{}"));
        assertThat(reader.retrieveClient(client).history()).hasSize(1);

        signals.report(command("{\"clientId\": " + client + ", \"openAlerts\": 0, \"confirmedAlerts\": 1, \"openWatchlistMatches\": 0}"));
        score = reader.retrieveClient(client);
        assertThat(score.effectiveTier()).isEqualTo("VERY_HIGH");
        assertThat(score.hardTrigger()).isTrue();
        assertThat(score.nextReviewDate()).isEqualTo("2027-12-02");
        assertThat(score.factors()).isNotEmpty();
        assertThat(score.history()).hasSize(2);
        assertThat(score.history().get(0)).satisfies(h -> {
            assertThat(h.tier()).isEqualTo("VERY_HIGH");
            assertThat(h.trigger()).isEqualTo("FRAUD_ENGINE");
            assertThat(h.factors()).isNotEmpty();
            assertThat(h.createdBy()).isEqualTo("maker");
        });
        assertThat(repository.currentProfileId(client)).isEqualTo(veryHigh);

        signals.report(command("{\"clientId\": " + client + ", \"openAlerts\": 0, \"confirmedAlerts\": 0, \"openWatchlistMatches\": 0}"));
        assertThat(reader.retrieveClient(client).effectiveTier()).isEqualTo("LOW");
    }

    @Test
    void aReviewMovesTheNextReviewOnFromToday() {
        assertThatThrownBy(() -> commands.review(client, command("{}"))).hasMessageContaining("not been calculated");
        commands.recalculate(client, command("{}"));
        db.jdbc().update("UPDATE m_client_risk_score SET next_review_date = ?", TODAY);
        assertThat(reader.retrieveClient(client).reviewDue()).isTrue();

        commands.review(client, command("{\"note\": \"Nothing new\"}"));

        final ClientRiskScoreData score = reader.retrieveClient(client);
        assertThat(score.reviewDue()).isFalse();
        assertThat(score.lastReviewedOn()).isEqualTo(TODAY.toString());
        assertThat(score.lastReviewedBy()).isEqualTo("maker");
        assertThat(score.reviewNote()).isEqualTo("Nothing new");
        commands.recalculate(client, command("{}"));
        assertThat(reader.retrieveClient(client).reviewNote()).isEqualTo("Nothing new");
    }

    @Test
    void anOverrideIsInForceFromItsApprovalUntilTheNightAfterItExpires() {
        final Long first = override("{\"tier\": \"HIGH\", \"reason\": \"Adverse media\", \"expiryDate\": \"2026-12-31\", "
                + "\"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}");
        assertThat(reader.retrieveClient(client).pendingOverride().id()).isEqualTo(first);
        when(user.getId()).thenReturn(CHECKER);
        overrides.approve(client, first, command("{\"note\": \"Agreed\"}"));

        ClientRiskScoreData score = reader.retrieveClient(client);
        assertThat(score.effectiveTier()).isEqualTo("HIGH");
        assertThat(score.computedTier()).isEqualTo("LOW");
        assertThat(score.activeOverride()).satisfies(o -> {
            assertThat(o.requestedBy()).isEqualTo("maker");
            assertThat(o.decidedBy()).isEqualTo("checker");
            assertThat(o.decisionNote()).isEqualTo("Agreed");
        });
        assertThat(score.history().get(0).overrideTier()).isEqualTo("HIGH");

        assertThat(maintenance.run()).isEqualTo(new RiskScoreMaintenanceService.RunSummary(0, 1, 0, 0));
        db.set("m_client_risk_override", first, "expiry_date", TODAY.minusDays(1));
        assertThat(maintenance.run()).isEqualTo(new RiskScoreMaintenanceService.RunSummary(1, 1, 1, 0));

        score = reader.retrieveClient(client);
        assertThat(score.activeOverride()).isNull();
        assertThat(score.effectiveTier()).isEqualTo("LOW");
        assertThat(score.overrides()).singleElement().satisfies(o -> assertThat(o.status()).isEqualTo("EXPIRED"));
    }

    @Test
    void overridesAreRejectedAndRemoved() {
        final Long rejected = override("{\"tier\": \"HIGH\", \"reason\": \"One\"}");
        overrides.reject(client, rejected, command("{\"note\": \"No grounds\"}"));
        assertThat(repository.findOverride(rejected).orElseThrow().status()).isEqualTo(RiskOverrideStatus.REJECTED);
        assertThatThrownBy(() -> overrides.reject(client, rejected, command("{\"note\": \"x\"}"))).hasMessageContaining("not waiting");
        assertThatThrownBy(() -> overrides.remove(client, rejected, command("{}"))).hasMessageContaining("no longer in force");

        final Long approved = override("{\"tier\": \"HIGH\", \"reason\": \"Two\"}");
        when(user.getId()).thenReturn(CHECKER);
        overrides.approve(client, approved, command("{}"));
        overrides.remove(client, approved, command("{}"));

        final ClientRiskScoreData score = reader.retrieveClient(client);
        assertThat(score.effectiveTier()).isEqualTo("LOW");
        assertThat(score.overrides().get(0).endedBy()).isEqualTo("checker");
        assertThatThrownBy(() -> overrides.request(9999L, command("{\"tier\": \"HIGH\", \"reason\": \"x\"}")))
                .isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void closedCustomersAreNotScored() {
        db.set("m_client", client, "status_enum", 600);
        assertThatThrownBy(() -> commands.recalculate(client, command("{}"))).isInstanceOf(GeneralPlatformDomainRuleException.class);
        assertThat(maintenance.run().scored()).isZero();
        assertThatThrownBy(() -> commands.recalculate(9999L, command("{}"))).isInstanceOf(ClientNotFoundException.class);
        assertThatThrownBy(() -> reader.retrieveClient(9999L)).isInstanceOf(ClientNotFoundException.class);
        assertThatThrownBy(() -> signals
                .report(command("{\"clientId\": 9999, \"openAlerts\": 0, \"confirmedAlerts\": 0, \"openWatchlistMatches\": 0}")))
                .isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void oneCustomerThatFailsDoesNotStopTheNightlyRun() {
        db.client("Jane Doe");
        // two compliance rows are fine, but a missing effective tier cannot be read
        commands.recalculate(client, command("{}"));
        db.jdbc().update("UPDATE m_client_risk_score SET effective_tier = 'BROKEN'");

        assertThat(maintenance.run()).isEqualTo(new RiskScoreMaintenanceService.RunSummary(0, 1, 1, 1));
    }

    @Test
    void aSettingsVersionIsDraftedActivatedAndReplaced() {
        final Long first = settings.create(command("{\"settings\": {\"mediumFrom\": 5}, \"description\": \"Stricter\"}")).getResourceId();
        settings.update(first, command("{\"settings\": {\"newCustomer\": 7}}"));
        assertThatThrownBy(() -> settings.create(command("{}"))).hasMessageContaining("already exists");
        when(user.getId()).thenReturn(CHECKER);
        settings.activate(first, command("{}"));
        final Long second = settings.create(command("{}")).getResourceId();
        when(user.getId()).thenReturn(MAKER);
        settings.activate(second, command("{}"));
        final Long third = settings.create(command("{}")).getResourceId();
        settings.discard(third, command("{}"));

        assertThat(reader.settings()).satisfiesExactly(v -> {
            assertThat(v.versionNo()).isEqualTo(2);
            assertThat(v.status()).isEqualTo("ACTIVE");
            assertThat(v.settings()).containsEntry("mediumFrom", 5).containsEntry("newCustomer", 7);
        }, v -> {
            assertThat(v.status()).isEqualTo("RETIRED");
            assertThat(v.description()).isEqualTo("Stricter");
            assertThat(v.createdBy()).isEqualTo("maker");
            assertThat(v.activatedBy()).isEqualTo("checker");
        });
        assertThatThrownBy(() -> settings.discard(first, command("{}"))).hasMessageContaining("not a draft");
        assertThatThrownBy(() -> settings.discard(third, command("{}"))).isInstanceOf(RiskScoreNotFoundException.class);
        commands.recalculate(client, command("{}"));
        assertThat(reader.retrieveClient(client).settingsVersion()).isEqualTo(2);
    }

    @Test
    void countriesAreListedWithTheirLevelAndTakenOffAgain() {
        final Long kenya = db.codeValue("COUNTRY", "Kenya");
        final Long angola = db.codeValue("COUNTRY", "Angola");
        final Long notACountry = db.codeValue("Gender", "Female");
        countries.update(kenya, command("{\"riskLevel\": \"LOW\"}"));
        countries.update(kenya,
                command("{\"riskLevel\": \"HIGH\", \"source\": \"FATF\", \"listDate\": \"2026-10-01\", \"confirmed\": true, "
                        + "\"notes\": \"Grey list\", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}"));

        assertThat(reader.countries()).satisfiesExactly(c -> {
            assertThat(c.countryId()).isEqualTo(angola);
            assertThat(c.riskLevel()).isEqualTo("NONE");
        }, c -> {
            assertThat(c.riskLevel()).isEqualTo("HIGH");
            assertThat(c.source()).isEqualTo("FATF");
            assertThat(c.listDate()).isEqualTo("2026-10-01");
            assertThat(c.confirmed()).isTrue();
            assertThat(c.lastModifiedBy()).isEqualTo("maker");
        });
        countries.update(kenya, command("{\"riskLevel\": \"NONE\"}"));
        assertThat(repository.findCountry(kenya).orElseThrow().riskLevel()).isEqualTo("NONE");
        assertThatThrownBy(() -> countries.update(notACountry, command("{\"riskLevel\": \"HIGH\"}")))
                .isInstanceOf(RiskScoreNotFoundException.class);
    }

    @Test
    void theListIsFilteredOrderedAndCounted() {
        final Long high = db.client("Adam High");
        final Long overridden = db.client("Zoe Overridden");
        score(client, 10, "LOW", "LOW", TODAY.plusDays(5), "2026-12-01 01:00:00");
        score(high, 70, "HIGH", "HIGH", TODAY, "2026-12-01 02:00:00");
        score(overridden, 20, "LOW", "VERY_HIGH", null, "2026-12-01 03:00:00");
        db.set("m_client", high, "office_id", HEAD_OFFICE);

        assertThat(ids(null, null, null, null, null, null)).containsExactly(overridden, high, client);
        assertThat(ids(null, null, null, null, null, "name")).containsExactly(high, client, overridden);
        assertThat(ids(null, null, null, null, null, "calculated")).containsExactly(overridden, high, client);
        assertThat(ids(null, null, null, null, null, "review").subList(0, 2)).containsExactly(high, client);
        assertThat(ids(List.of(RiskTier.LOW, RiskTier.HIGH), null, null, null, null, null)).containsExactly(high, client);
        assertThat(ids(null, true, null, null, null, null)).containsExactly(high);
        assertThat(ids(null, false, null, null, null, null)).containsExactly(overridden, client);
        assertThat(ids(null, null, true, null, null, null)).containsExactly(overridden);
        assertThat(ids(null, null, false, null, null, null)).containsExactly(high, client);
        assertThat(ids(null, null, null, BRANCH, null, null)).containsExactly(overridden, client);
        assertThat(ids(null, null, null, null, "okello", null)).containsExactly(client);
        assertThat(ids(null, null, null, null, "ab" + client, null)).containsExactly(client);

        final Map<String, Object> page = reader.list(null, null, null, null, null, null, 1, 1);
        assertThat(page.get("totalFilteredRecords")).isEqualTo(3L);
        assertThat((List<?>) page.get("pageItems")).hasSize(1);
        assertThat(page.get("tierCounts")).isEqualTo(Map.of("LOW", 1L, "MEDIUM", 0L, "HIGH", 1L, "VERY_HIGH", 1L));
    }

    @Test
    void tierChangesAreReadOnFromTheLastRow() {
        final Long second = db.client("Second");
        final Long third = db.client("Third");
        score(client, 1, "LOW", "LOW", null, "2026-12-01 01:00:00.123456");
        score(second, 1, "LOW", "HIGH", null, "2026-12-01 01:00:00.123456");
        score(third, 1, "LOW", "LOW", null, "2026-12-01 02:00:00");

        final RiskTierChange first = reader.tierChanges(LocalDateTime.of(2026, 1, 1, 0, 0), null, 1).get(0);
        assertThat(first.clientId()).isEqualTo(client);
        final LocalDateTime since = OffsetDateTime.parse(first.changedOn()).toLocalDateTime();
        assertThat(reader.tierChanges(since, first.clientId(), null)).extracting(RiskTierChange::clientId).containsExactly(second, third);
    }

    private Long override(String json) {
        return overrides.request(client, command(json)).getResourceId();
    }

    private void address(Long country, boolean active) {
        db.row("m_client_address",
                Map.of("client_id", client, "address_id", db.row("m_address", Map.of("country_id", country)), "is_active", active));
    }

    private void score(Long id, int score, String computed, String effective, LocalDate review, String at) {
        db.jdbc()
                .update("INSERT INTO m_client_risk_score (client_id, score, computed_tier, effective_tier, calculated_on_utc, "
                        + "tier_changed_on_utc, first_scored_on, next_review_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", id, score, computed,
                        effective, java.sql.Timestamp.valueOf(at), java.sql.Timestamp.valueOf(at), TODAY, review);
    }

    @SuppressWarnings("unchecked")
    private List<Long> ids(List<RiskTier> tiers, Boolean reviewDue, Boolean overridden, Long office, String search, String order) {
        return ((List<RiskClientListItem>) reader.list(tiers, reviewDue, overridden, office, search, order, null, null).get("pageItems"))
                .stream().map(RiskClientListItem::clientId).toList();
    }
}
