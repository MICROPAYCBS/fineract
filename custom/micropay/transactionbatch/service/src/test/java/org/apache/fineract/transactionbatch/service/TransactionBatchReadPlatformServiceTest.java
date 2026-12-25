/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.transactionbatch.service;

import static org.apache.fineract.transactionbatch.service.BatchWorld.JINJA;
import static org.apache.fineract.transactionbatch.service.BatchWorld.KAMPALA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.organisation.monetary.domain.OrganisationCurrencyRepository;
import org.apache.fineract.transactionbatch.data.TransactionBatchAccountData;
import org.apache.fineract.transactionbatch.data.TransactionBatchData;
import org.apache.fineract.transactionbatch.data.TransactionBatchItemData;
import org.apache.fineract.transactionbatch.data.TransactionBatchPageData;
import org.apache.fineract.transactionbatch.data.TransactionBatchSummaryData;
import org.apache.fineract.transactionbatch.domain.TransactionBatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * Runs the module's own SQL on an in-memory database in PostgreSQL mode; see transactionbatch-schema.sql for its rows.
 */
class TransactionBatchReadPlatformServiceTest {

    private final BatchWorld world = new BatchWorld();
    private TransactionBatchReadPlatformService reads;

    @BeforeEach
    void createDatabase() {
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("transactionbatch-schema.sql")).execute(source);
        final DatabaseSpecificSQLGenerator sql = mock(DatabaseSpecificSQLGenerator.class);
        when(sql.limit(anyInt(), anyInt())).thenAnswer(call -> "limit " + call.getArgument(0) + " offset " + call.getArgument(1));
        this.reads = new TransactionBatchReadPlatformService(new JdbcTemplate(source), new NamedParameterJdbcTemplate(source), sql,
                this.world.access, this.world.settingRepository, mock(OrganisationCurrencyRepository.class));
        stored(51L, KAMPALA);
        stored(52L, JINJA);
        stored(53L, KAMPALA);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void searchFindsTheBatchesOfTheUsersBranches() {
        assertThat(ids(search(null, null))).containsExactly(53L, 52L, 51L);
        this.world.userIn(JINJA);
        assertThat(ids(search(null, null))).containsExactly(52L);
        assertThatThrownBy(() -> this.reads.search(KAMPALA, null, null, null, null, null, null, null, null, null, null))
                .isInstanceOf(NoAuthorizationException.class);
        verify(this.world.user, org.mockito.Mockito.atLeastOnce()).validateHasReadPermission("TRANSACTIONBATCH");
    }

    @Test
    void searchNarrowsByEachFilter() {
        assertThat(ids(this.reads.search(KAMPALA, null, null, null, null, null, null, null, null, null, null))).containsExactly(53L, 51L);
        assertThat(ids(this.reads.search(null, 8L, null, null, null, null, null, null, null, null, null))).containsExactly(52L);
        assertThat(ids(this.reads.search(null, null, 51L, null, null, null, null, null, null, null, null))).containsExactly(51L);
        assertThat(ids(this.reads.search(null, null, null, " 10053 ", null, null, null, null, null, null, null))).containsExactly(53L);
    }

    @Test
    void searchTakesDaysInTheTenantsTimeZone() {
        final LocalDate second = LocalDate.of(2026, 12, 2);
        assertThat(ids(this.reads.search(null, null, null, null, second, second, null, null, null, null, null)))
                .as("21:00 UTC is midnight in Kampala").containsExactly(52L);
        assertThatThrownBy(() -> this.reads.search(null, null, null, null, second, second.minusDays(1), null, null, null, null, null))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void searchKnowsABatchWaitingForApprovalAsSubmitted() {
        assertThat(ids(search("submitted", null))).containsExactly(53L);
        assertThat(ids(search("INACTIVE", null))).isEmpty();
        assertThat(ids(search("POSTED", null))).containsExactly(51L);
        assertThatThrownBy(() -> search("LOST", null)).isInstanceOf(PlatformApiDataValidationException.class);
        final TransactionBatchData waiting = search("SUBMITTED", null).pageItems().get(0);
        assertThat(waiting.status()).isEqualTo("SUBMITTED");
        assertThat(waiting.pendingCommandId()).isEqualTo(900L);
    }

    @Test
    void searchSortsAndPages() {
        assertThat(ids(search(null, "description"))).containsExactly(53L, 52L, 51L);
        assertThat(ids(search(null, "officeName"))).startsWith(52L);
        assertThat(ids(search(null, "status"))).containsExactly(53L, 52L, 51L);
        assertThat(ids(search(null, "code"))).startsWith(51L);
        assertThat(ids(search(null, "createdOn"))).startsWith(51L);
        assertThat(ids(search(null, "b.id; drop table m_txn_batch"))).startsWith(51L);
        final TransactionBatchPageData page = this.reads.search(null, null, null, null, null, null, null, 1, 1, null, "desc");
        assertThat(page.totalFilteredRecords()).isEqualTo(3);
        assertThat(ids(page)).containsExactly(52L);
        assertThat(ids(this.reads.search(null, null, null, null, null, null, null, -1, 0, null, null))).hasSize(3);
    }

    @Test
    void aBatchIsReadWithItsLinesAndTotals() {
        final TransactionBatchData plain = this.reads.retrieveOne(52L, null);
        assertThat(plain.items()).isNull();
        assertThat(plain.summary()).isNull();
        assertThat(plain.frequencyUnit()).isEqualTo("MONTHS");
        assertThat(plain.submittedBy()).isNull();

        final TransactionBatchData full = this.reads.retrieveOne(51L, "items,summary");
        assertThat(full.createdByUsername()).isEqualTo("mary");
        assertThat(full.officeName()).isEqualTo("Kampala");
        assertThat(full.decidedBy()).isEqualTo(8L);
        assertThat(full.copiedFromBatchId()).isEqualTo(50L);
        assertThat(full.items()).hasSize(4);
        assertThat(full.summary())
                .extracting(TransactionBatchSummaryData::currencyCode, TransactionBatchSummaryData::numberOfDebits,
                        TransactionBatchSummaryData::numberOfCredits, TransactionBatchSummaryData::balanced)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("UGX", 1, 2, true),
                        org.assertj.core.groups.Tuple.tuple("USD", 1, 0, false));
        assertThat(full.summary().get(1).netDifference()).isEqualByComparingTo("5");
    }

    @Test
    void aLineShowsItsAccountBranchAndFailedRuns() {
        final List<TransactionBatchItemData> lines = this.reads.items(51L);

        final TransactionBatchItemData gl = lines.get(0);
        assertThat(gl.accountNumber()).isEqualTo("5001");
        assertThat(gl.accountTitle()).isEqualTo("Salaries");
        assertThat(gl.debitAmount()).isEqualByComparingTo("100");
        assertThat(gl.creditAmount()).isNull();
        assertThat(gl.officeName()).isEqualTo("Kampala");
        assertThat(gl.crossBranch()).isFalse();
        final TransactionBatchItemData customer = lines.get(1);
        assertThat(customer.accountNumber()).isEqualTo("000000042");
        assertThat(customer.accountTitle()).isEqualTo("Okot John");
        assertThat(customer.status()).isEqualTo("SUSPENDED");
        assertThat(customer.error()).isEqualTo("Account blocked");
        assertThat(customer.suspendedRunCount()).isEqualTo(2);
        assertThat(customer.repairPostingId()).as("the oldest failure is repaired first").isEqualTo(72L);
        assertThat(customer.officeName()).isEqualTo("Jinja");
        assertThat(customer.crossBranch()).isTrue();
        assertThat(lines.get(2).officeId()).isEqualTo(JINJA);
        assertThat(lines.get(2).crossBranch()).isTrue();
    }

    @Test
    void theAccountSearchOffersActiveSavingsOfTheUsersBranches() {
        assertThat(this.reads.accounts("AK", null, null)).extracting(TransactionBatchAccountData::accountNo).containsExactly("000000041",
                "000000043");
        assertThat(this.reads.accounts(null, " ugx ", 51L))
                .extracting(TransactionBatchAccountData::clientName, TransactionBatchAccountData::crossBranch).containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Akello Grace", false), org.assertj.core.groups.Tuple.tuple("Okot John", true));
        this.world.userIn(JINJA);
        assertThat(this.reads.accounts("", null, null)).singleElement().satisfies(account -> {
            assertThat(account.id()).isEqualTo(42L);
            assertThat(account.officeName()).isEqualTo("Jinja");
            assertThat(account.crossBranch()).isNull();
        });
    }

    @Test
    void theTemplateAndTheSettingsListWhatTheScreensNeed() {
        assertThat(this.reads.template().businessDate()).isEqualTo(BatchWorld.TODAY);
        assertThat(this.reads.template().statuses()).contains("SUBMITTED", "PARTIALLY_POSTED");
        assertThat(this.reads.template().frequencyUnits()).containsExactly("DAYS", "WEEKS", "MONTHS", "YEARS");
        when(this.world.settingRepository.findAll()).thenReturn(List.copyOf(this.world.currencySettings.values()));
        assertThat(this.reads.settings().currencies()).singleElement()
                .satisfies(c -> assertThat(c.suspenseGlAccountId()).isEqualTo(BatchWorld.SUSPENSE));
        assertThat(this.reads.settings().codePrefix()).isEqualTo("100");
    }

    private void stored(final Long id, final long officeId) {
        final TransactionBatch batch = new TransactionBatch();
        batch.setId(id);
        batch.setOfficeId(officeId);
        this.world.batches.put(id, batch);
    }

    private TransactionBatchPageData search(final String status, final String orderBy) {
        return this.reads.search(null, null, null, null, null, null, status, null, null, orderBy, orderBy == null ? null : "asc");
    }

    private static List<Long> ids(final TransactionBatchPageData page) {
        return page.pageItems().stream().map(TransactionBatchData::id).toList();
    }
}
