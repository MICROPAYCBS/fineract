/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.blacklist.service;

import static org.apache.fineract.fraud.FraudDatabase.BRANCH;
import static org.apache.fineract.fraud.FraudDatabase.HEAD_OFFICE;
import static org.apache.fineract.fraud.FraudDatabase.MAKER;
import static org.apache.fineract.fraud.FraudDatabase.TODAY;
import static org.apache.fineract.fraud.FraudDatabase.command;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.apache.fineract.fraud.FraudDatabase;
import org.apache.fineract.fraud.SavingsBlocks;
import org.apache.fineract.fraud.blacklist.data.BlacklistCheckData;
import org.apache.fineract.fraud.blacklist.data.BlacklistEntryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistFlag;
import org.apache.fineract.fraud.blacklist.data.BlacklistSourceType;
import org.apache.fineract.fraud.blacklist.data.BlacklistStatus;
import org.apache.fineract.fraud.blacklist.exception.BlacklistCategoryNotFoundException;
import org.apache.fineract.fraud.blacklist.exception.BlacklistEntryNotFoundException;
import org.apache.fineract.fraud.blacklist.service.BlacklistRepository.BlacklistFilter;
import org.apache.fineract.fraud.hold.service.FraudHoldRepository;
import org.apache.fineract.fraud.hold.service.FraudHoldTargetRepository;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

/**
 * The blacklist with its real SQL: entries, the account blocks they make, the nightly upkeep, search and categories.
 */
class BlacklistOnDatabaseTest {

    private static final String DATES = ", \"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"}";

    private final FraudDatabase db = new FraudDatabase();
    private final BlacklistRepository repository = new BlacklistRepository(db.jdbc());
    private final BlacklistReadService reader = new BlacklistReadService(repository);
    private BlacklistWriteService underTest;
    private BlacklistMaintenanceService maintenance;
    private Long client;
    private Long savings;
    private Long reason;

    @BeforeEach
    void setUp() {
        FraudDatabase.signIn();
        final AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(MAKER);
        when(user.getStaffId()).thenReturn(db.row("m_staff", Map.of("display_name", "Maker, Mary")));
        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(user);
        final FromJsonHelper json = new FromJsonHelper();
        final BlacklistEffectService effects = new BlacklistEffectService(repository, new FraudHoldRepository(db.jdbc()),
                new FraudHoldTargetRepository(db.jdbc()), SavingsBlocks.on(db), json);
        underTest = new BlacklistWriteService(context, new BlacklistDataValidator(json, repository), repository, effects);
        maintenance = new BlacklistMaintenanceService(repository, effects, context,
                new DataSourceTransactionManager(db.jdbc().getDataSource()));
        client = db.client("Brian Okello");
        savings = db.savings(client, "UGX");
        reason = db.codeValue("BlacklistReason", "Confirmed fraud");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void anEntryIsStoredWithEverythingSentAndBlocksTheAccounts() {
        final Long category = category("aml");
        final Long risk = db.row("m_risk", Map.of("risk_name", "Laundering"));

        final Long id = entry("\"categoryId\": " + category + ", \"riskId\": " + risk + ", \"sourceType\": \"WATCHLIST\", "
                + "\"reference\": \"UN-7\", \"comments\": \"Seen\", \"endDate\": \"2027-01-31\", \"reviewDate\": \"2027-01-01\", "
                + "\"blockDeposits\": true, \"blockTransfers\": true");

        final BlacklistEntryData stored = reader.retrieveEntry(client, id);
        assertThat(stored.flags()).containsExactlyInAnyOrder(BlacklistFlag.BLOCK_DEPOSITS, BlacklistFlag.BLOCK_TRANSFERS,
                BlacklistFlag.SANCTIONS_MATCH);
        assertThat(stored.getStatus()).isEqualTo(BlacklistStatus.ACTIVE);
        assertThat(stored.isInForce()).isTrue();
        assertThat(stored.getClientName()).isEqualTo("Brian Okello");
        assertThat(stored.getReasonName()).isEqualTo("Confirmed fraud");
        assertThat(stored.getCategoryCode()).isEqualTo("AML");
        assertThat(stored.getRiskName()).isEqualTo("Laundering");
        assertThat(stored.getSourceType()).isEqualTo(BlacklistSourceType.WATCHLIST);
        assertThat(stored.getReference()).isEqualTo("UN-7");
        assertThat(stored.getStartDate()).isEqualTo(TODAY.toString());
        assertThat(stored.getEndDate()).isEqualTo("2027-01-31");
        assertThat(stored.getApprovedByName()).isEqualTo("Maker, Mary");
        assertThat(stored.getCreatedByUsername()).isEqualTo("maker");
        assertThat(stored.getOfficeName()).isEqualTo("Gulu");
        assertThat(stored.getBlockedAccounts()).isEqualTo(1);
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK);
    }

    @Test
    void changingAndRemovingAnEntryMovesTheBlocksWithIt() {
        final Long id = entry("\"blockDeposits\": true, \"blockWithdrawals\": true, \"comments\": \"Keep\"");

        underTest.updateEntry(client, id, command("{\"blockDeposits\": false}"));
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK_DEBIT);
        assertThat(reader.retrieveEntry(client, id).getComments()).isEqualTo("Keep");

        underTest.removeEntry(client, id, command("{\"note\": \"Cleared\"}"));
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.NONE);
        assertThat(reader.retrieveClientEntries(client)).extracting(BlacklistEntryData::getStatus).containsExactly(BlacklistStatus.REMOVED);
        assertThatThrownBy(() -> underTest.removeEntry(client, id, command("{}"))).hasMessageContaining("already removed");
        assertThatThrownBy(() -> underTest.updateEntry(client, id, command("{\"comments\": \"x\"}"))).hasMessageContaining("been removed");
    }

    @Test
    void aMaturedDepositIsBlockedAndUnblockedToo() {
        db.set("m_savings_account", savings, "status_enum", 800);
        final Long id = entry("\"blockDeposits\": true, \"blockWithdrawals\": true");
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK);
        underTest.updateEntry(client, id, command("{\"blockDeposits\": false}"));
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK_DEBIT);
        underTest.removeEntry(client, id, command("{}"));
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.NONE);
    }

    @Test
    void anotherEntryKeepsTheBlockWhenOneIsRemoved() {
        final Long first = entry("\"blockWithdrawals\": true");
        final Long second = entry("\"blockTransfers\": true");

        underTest.removeEntry(client, first, command("{}"));

        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK_DEBIT);
        assertThat(repository.findEffects(second)).hasSize(1);
    }

    @Test
    void anEntryIsReachedOnlyThroughItsOwnCustomer() {
        final Long id = entry("\"pep\": true");
        final Long other = db.client("Someone Else");
        assertThatThrownBy(() -> reader.retrieveEntry(other, id)).isInstanceOf(BlacklistEntryNotFoundException.class);
        assertThatThrownBy(() -> underTest.removeEntry(other, id, command("{}"))).isInstanceOf(BlacklistEntryNotFoundException.class);
        assertThatThrownBy(() -> reader.retrieveClientEntries(9999L)).isInstanceOf(ClientNotFoundException.class);
        assertThatThrownBy(() -> underTest.createEntry(9999L, command("{\"reasonId\": " + reason + "}")))
                .isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void referencesToOtherTablesMustExist() {
        final Long notAReason = db.codeValue("Gender", "Female");
        assertThatThrownBy(() -> underTest.createEntry(client,
                command("{\"reasonId\": " + notAReason + ", \"categoryId\": 77, \"riskId\": 78, \"sourceType\": \"GOSSIP\"}")))
                .isInstanceOfSatisfying(PlatformApiDataValidationException.class, e -> assertThat(e.getErrors())
                        .extracting(error -> error.getParameterName()).contains("reasonId", "categoryId", "riskId", "sourceType"));
        assertThat(reader.retrieveClientEntries(client)).isEmpty();
    }

    @Test
    void theNightlyRunEndsExpiredEntriesFlagsReviewsAndPlacesMissingBlocks() {
        final Long expired = entry("\"blockDeposits\": true");
        final Long due = entry("\"pep\": true");
        final Long starting = entry("\"startDate\": \"2026-12-03\", \"blockWithdrawals\": true");
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK_CREDIT);
        db.set("m_client_blacklist", expired, "start_date", TODAY.minusDays(9));
        db.set("m_client_blacklist", expired, "end_date", TODAY.minusDays(1));
        db.set("m_client_blacklist", due, "review_date", TODAY);
        db.set("m_client_blacklist", starting, "start_date", TODAY);

        final BlacklistMaintenanceService.RunSummary summary = maintenance.run();

        assertThat(summary).isEqualTo(new BlacklistMaintenanceService.RunSummary(1, 1, 1, 0));
        assertThat(reader.retrieveEntry(client, expired).getStatus()).isEqualTo(BlacklistStatus.REMOVED);
        assertThat(reader.retrieveEntry(client, due).getStatus()).isEqualTo(BlacklistStatus.PENDING_REVIEW);
        assertThat(reader.retrieveEntry(client, due).isInForce()).isTrue();
        assertThat(SavingsBlocks.of(db, savings)).isEqualTo(SavingsBlocks.BLOCK_DEBIT);
        assertThat(maintenance.run()).isEqualTo(new BlacklistMaintenanceService.RunSummary(0, 0, 1, 0));
    }

    @Test
    void oneEntryThatFailsDoesNotStopTheNightlyRun() {
        final Long broken = entry("\"blockDeposits\": true");
        final Long fine = entry("\"pep\": true");
        for (Long id : List.of(broken, fine)) {
            db.set("m_client_blacklist", id, "start_date", TODAY.minusDays(9));
            db.set("m_client_blacklist", id, "end_date", TODAY.minusDays(1));
        }
        // the account is unblocked in a way the effect cannot follow: its effect type is not known
        db.jdbc().update("UPDATE m_client_blacklist_effect SET effect_type = 'UNKNOWN'");

        final BlacklistMaintenanceService.RunSummary summary = maintenance.run();

        assertThat(summary.expired()).isEqualTo(1);
        // tried twice: as an expired entry, and as one that is over but still has a block
        assertThat(summary.failed()).isEqualTo(2);
        assertThat(reader.retrieveEntry(client, fine).getStatus()).isEqualTo(BlacklistStatus.REMOVED);
        assertThat(reader.retrieveEntry(client, broken).getStatus()).isEqualTo(BlacklistStatus.ACTIVE);
    }

    @Test
    void anAccountActivatedLaterGetsTheBlocksOfItsOwner() {
        entry("\"blockWithdrawals\": true");
        final Long later = db.savings(client, "UGX");

        maintenance.syncClient(client);

        assertThat(SavingsBlocks.of(db, later)).isEqualTo(SavingsBlocks.BLOCK_DEBIT);
        assertThat(repository.hasInForceEntryWith(client, BlacklistFlag.BLOCK_WITHDRAWALS, TODAY)).isTrue();
        assertThat(repository.hasInForceEntryWith(client, BlacklistFlag.BLOCK_ACCOUNT_OPENING, TODAY)).isFalse();
        assertThat(repository.hasInForceEntryWith(client, BlacklistFlag.BLOCK_WITHDRAWALS, TODAY.minusDays(1))).isFalse();
    }

    @Test
    void theListIsFilteredAndPaged() {
        final Long category = category("AML");
        final Long first = entry("\"categoryId\": " + category + ", \"reference\": \"Case-7\", \"blockDeposits\": true");
        final Long second = entry("\"sourceType\": \"REGULATOR\", \"startDate\": \"2027-01-01\", \"reviewDate\": \"2027-01-02\"");
        final Long removed = entry("\"pep\": true");
        underTest.removeEntry(client, removed, command("{}"));
        db.set("m_client_blacklist", first, "review_date", TODAY);

        assertThat(found(filter(null, null, null, null, null, null, null, null, null))).containsExactly(removed, second, first);
        assertThat(found(filter(BlacklistStatus.REMOVED, null, null, null, null, null, null, null, null))).containsExactly(removed);
        assertThat(found(filter(null, category, reason, null, null, null, null, null, null))).containsExactly(first);
        assertThat(found(filter(null, null, null, BlacklistSourceType.REGULATOR, null, null, null, null, null))).containsExactly(second);
        assertThat(found(filter(null, null, null, null, BlacklistFlag.BLOCK_DEPOSITS, null, null, null, null))).containsExactly(first);
        assertThat(found(filter(null, null, null, null, null, true, null, null, null))).containsExactly(first);
        assertThat(found(filter(null, null, null, null, null, false, null, null, null))).containsExactly(removed, second);
        assertThat(found(filter(null, null, null, null, null, null, true, null, null))).containsExactly(first);
        assertThat(found(filter(null, null, null, null, null, null, null, HEAD_OFFICE, null))).isEmpty();
        assertThat(found(filter(null, null, null, null, null, null, null, BRANCH, "case-7"))).containsExactly(first);

        final BlacklistRepository.PageResult page = reader
                .retrieveEntries(new BlacklistFilter(null, null, null, null, null, null, null, null, null, 1, 1));
        assertThat(page.totalFilteredRecords()).isEqualTo(3);
        assertThat(page.pageItems()).extracting(BlacklistEntryData::getId).containsExactly(second);
        assertThat(BlacklistReadService.limit(null)).isEqualTo(50);
        assertThat(BlacklistReadService.limit(5000)).isEqualTo(1000);
        assertThat(BlacklistReadService.offset(-1)).isZero();
    }

    @Test
    void theSearchFindsAnAccountNumberWithLettersInIt() {
        final Long id = entry("\"pep\": true");
        assertThat(found(filter(null, null, null, null, null, null, null, null, "AB" + client))).containsExactly(id);
        assertThat(found(filter(null, null, null, null, null, null, null, null, "ab" + client))).containsExactly(id);
        assertThat(found(filter(null, null, null, null, null, null, null, null, "OKELLO"))).containsExactly(id);
    }

    @Test
    void anIdentifierIsCheckedAgainstEntriesInForce() {
        db.row("m_client_identifier", Map.of("client_id", client, "document_type_id", db.codeValue("Customer Identifier", "Passport"),
                "document_key", " cm12x "));
        assertThat(reader.check("CM12X").matches()).isEmpty();
        entry("\"pep\": true");
        assertThat(reader.check("CM12X").blocksAccountOpening()).isFalse();
        entry("\"blockAccountOpening\": true");

        final BlacklistCheckData check = reader.check(" Cm12X ");
        assertThat(check.identifier()).isEqualTo("Cm12X");
        assertThat(check.blocksAccountOpening()).isTrue();
        assertThat(check.matches()).singleElement().satisfies(m -> {
            assertThat(m.clientId()).isEqualTo(client);
            assertThat(m.identifierType()).isEqualTo("Passport");
            assertThat(m.entries()).hasSize(2);
        });
        assertThat(reader.check(" ").matches()).isEmpty();
        assertThat(reader.check(null).identifier()).isNull();
    }

    @Test
    void categoriesHaveUniqueCodes() {
        final Long id = category("aml");
        underTest.updateCategory(id, command(
                "{\"categoryCode\": \"AML\", \"description\": \"Money laundering\", \"riskLevel\": \"HIGH\", \"regulatory\": true}"));
        assertThat(reader.retrieveCategory(id)).satisfies(c -> {
            assertThat(c.categoryCode()).isEqualTo("AML");
            assertThat(c.description()).isEqualTo("Money laundering");
            assertThat(c.regulatory()).isTrue();
            assertThat(c.amlRelevant()).isTrue();
        });
        assertThatThrownBy(() -> category("Aml")).isInstanceOf(PlatformApiDataValidationException.class);
        assertThat(reader.retrieveCategories()).hasSize(1);
        assertThatThrownBy(() -> reader.retrieveCategory(99L)).isInstanceOf(BlacklistCategoryNotFoundException.class);
        assertThatThrownBy(() -> underTest.updateCategory(99L, command("{}"))).isInstanceOf(BlacklistCategoryNotFoundException.class);
    }

    private Long entry(String fields) {
        return underTest.createEntry(client, command("{\"reasonId\": " + reason + ", " + fields + DATES)).getResourceId();
    }

    private Long category(String code) {
        return underTest.createCategory(command("{\"categoryCode\": \"" + code + "\", \"amlRelevant\": true}")).getResourceId();
    }

    private List<Long> found(BlacklistFilter filter) {
        final BlacklistRepository.PageResult page = reader.retrieveEntries(filter);
        assertThat(page.totalFilteredRecords()).isEqualTo(page.pageItems().size());
        return page.pageItems().stream().map(BlacklistEntryData::getId).toList();
    }

    private static BlacklistFilter filter(BlacklistStatus status, Long categoryId, Long reasonId, BlacklistSourceType source,
            BlacklistFlag flag, Boolean inForce, Boolean reviewDue, Long officeId, String search) {
        return new BlacklistFilter(status, categoryId, reasonId, source, flag, inForce, reviewDue, officeId, search, 50, 0);
    }
}
