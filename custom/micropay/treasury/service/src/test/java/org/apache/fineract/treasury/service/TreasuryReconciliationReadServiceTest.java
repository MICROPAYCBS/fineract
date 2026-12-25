/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryReconMatchData;
import org.apache.fineract.treasury.data.TreasuryReconciliationData;
import org.apache.fineract.treasury.data.TreasuryStatementLineData;
import org.apache.fineract.treasury.data.TreasuryUnmatchedData;
import org.apache.fineract.treasury.data.TreasuryUnmatchedEntryData;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountStatus;
import org.apache.fineract.treasury.domain.TreasuryStatementFormatRepository;
import org.apache.fineract.treasury.exception.TreasuryAccountNotFoundException;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

/**
 * How far an account is reconciled and what is still unmatched, by age. The queries themselves run against a database
 * in the integration test.
 */
class TreasuryReconciliationReadServiceTest {

    private static final LocalDate TODAY = LimitFixtures.AS_OF;

    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final TreasuryAccountRepository accounts = mock(TreasuryAccountRepository.class);
    private final TreasuryBalanceReader balances = mock(TreasuryBalanceReader.class);
    private final TreasuryReconciliationReadService service = new TreasuryReconciliationReadService(this.jdbc, this.accounts,
            mock(TreasuryStatementFormatRepository.class), this.balances);

    private final List<Map<String, Object>> statements = new ArrayList<>();
    private final List<Map<String, Object>> lines = new ArrayList<>();
    private final List<Map<String, Object>> entries = new ArrayList<>();
    private final List<Map<String, Object>> matches = new ArrayList<>();
    private final List<Map<String, Object>> items = new ArrayList<>();
    private final List<SqlParameterSource> entryQueries = new ArrayList<>();
    private List<TreasuryAccount> storedAccounts;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        StoredEntities.setTenant();
        this.storedAccounts = StoredEntities.keep(this.accounts);
        when(this.accounts.findAll()).thenReturn(this.storedAccounts);
        account(TreasuryAccountStatus.ACTIVE);
        when(this.jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class))).thenAnswer(call -> {
            final String sql = call.getArgument(0);
            final SqlParameterSource params = call.getArgument(1);
            final RowMapper<Object> mapper = call.getArgument(2);
            if (sql.contains("acc_gl_journal_entry je")) {
                this.entryQueries.add(params);
                return rows(this.entries, mapper);
            }
            if (sql.startsWith("SELECT MIN(period_from)")) {
                final LocalDate from = this.statements.stream().map(s -> (LocalDate) s.get("period_from")).min(LocalDate::compareTo)
                        .orElse(null);
                final Map<String, Object> row = new HashMap<>();
                row.put("period_from", from);
                return rows(List.of(row), mapper);
            }
            if (sql.contains("m_treasury_recon_match_item")) {
                return rows(this.items, mapper);
            }
            if (sql.contains("m_treasury_recon_match m")) {
                return rows(byId(this.matches, params), mapper);
            }
            if (sql.contains("m_treasury_statement s")) {
                return rows(byId(this.statements, params), mapper);
            }
            return rows(this.lines, mapper);
        });
        when(this.jdbc.queryForList(anyString(), any(SqlParameterSource.class), eq(String.class))).thenReturn(List.of("Deposit"));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void anAccountWithoutAStatementHasNothingToReconcile() {
        entry(1, 0, "10");
        final TreasuryReconciliationData data = this.service.retrieveAccountReconciliation(1L);
        assertThat(data.statementCount()).isZero();
        assertThat(data.reconciliationFrom()).isNull();
        assertThat(data.unmatchedJournalEntries()).isZero();
        assertThat(data.lastReconciledDate()).isNull();
        assertThat(data.difference()).isNull();
        assertThat(this.entryQueries).isEmpty();
    }

    @Test
    void anAccountIsReconciledUpToTheFirstStatementThatIsNot() {
        // stored out of order; the third is reconciled, but the second before it is not
        statement(3, 10, 1, "RECONCILED", "300", 0);
        statement(1, 30, 21, "RECONCILED", "100", 0);
        statement(2, 20, 11, "IMPORTED", "200", 2);
        entry(1, 5, "10");
        when(this.balances.glBalances(List.of(1L), TODAY.minusDays(21))).thenReturn(Map.of(1L, new BigDecimal("97")));

        final TreasuryReconciliationData data = this.service.retrieveAccountReconciliation(1L);
        assertThat(data.statementCount()).isEqualTo(3);
        assertThat(data.reconciledStatementCount()).isEqualTo(2);
        assertThat(data.lastReconciledDate()).isEqualTo(TODAY.minusDays(21));
        assertThat(data.statementBalance()).isEqualByComparingTo("100");
        assertThat(data.difference()).isEqualByComparingTo("3");
        assertThat(data.unmatchedStatementLines()).isEqualTo(2);
        assertThat(data.unmatchedJournalEntries()).isEqualTo(1);
        assertThat(this.entryQueries.getFirst().getValue("fromDate")).isEqualTo(TODAY.minusDays(30));

        assertThat(this.service.reconStatus(1L).unreconciledCount()).isEqualTo(3);
        assertThat(this.service.reconStatus(1L).lastReconciledDate()).isEqualTo(TODAY.minusDays(21));
    }

    @Test
    void whatIsUnmatchedByAge() {
        statement(1, 200, 0, "IMPORTED", "0", 5);
        long id = 0;
        for (final int age : new int[] { 0, 7, 8, 30, 31, 90, 91 }) {
            line(++id, age, "UNMATCHED");
        }
        entry(1, 7, "10");
        entry(2, 100, "20");
        entry(3, 40, "30");

        assertThat(ages("0-7")).containsExactly(0L, 7L);
        assertThat(ages("8-30")).containsExactly(8L, 30L);
        assertThat(ages("31-90")).containsExactly(31L, 90L);
        assertThat(ages("90+")).containsExactly(91L);
        final TreasuryUnmatchedData all = this.service.retrieveUnmatched(1L, null);
        assertThat(all.statementLines()).hasSize(7);
        assertThat(all.journalEntries()).as("oldest first").extracting(TreasuryUnmatchedEntryData::ageDays).containsExactly(100L, 40L, 7L);
        assertThat(all.journalEntries().getFirst().description()).isEqualTo("Deposit");
        assertThat(this.service.retrieveUnmatched(1L, "90+").journalEntries()).hasSize(1);
        StoredEntities.assertRefused("reconciliation.age.bucket.unknown", () -> this.service.retrieveUnmatched(1L, "0-90"));
    }

    @Test
    void withoutAnAccountOnlyActiveOnesAreListed() {
        statement(1, 10, 0, "IMPORTED", "0", 1);
        account(TreasuryAccountStatus.CLOSED);
        entry(1, 1, "10");
        assertThat(this.service.retrieveUnmatched(null, null).journalEntries()).hasSize(1).allMatch(e -> e.treasuryAccountId() == 1L);
        assertThatThrownBy(() -> this.service.retrieveUnmatched(9L, null)).isInstanceOf(TreasuryAccountNotFoundException.class);
    }

    @Test
    void onlyAnUnmatchedLineHasAnAge() {
        statement(1, 10, 0, "IMPORTED", "0", 1);
        line(1, 4, "UNMATCHED");
        line(2, 4, "MATCHED");
        assertThat(this.service.retrieveLines(1L, "matched")).extracting(TreasuryStatementLineData::ageDays).containsExactly(4L, null);
        StoredEntities.assertRefused("statement.not.found", () -> this.service.retrieveLines(8L, null));
    }

    @Test
    void aMatchIsShownWithItsLinesAndEntries() {
        this.matches.add(Map.of("id", 6L, "treasury_account_id", 1L, "match_rule", "MANUAL", "status", "ACTIVE", "matched_by", 5L));
        this.items.add(Map.of("statement_line_id", 1L, "amount", new BigDecimal("10")));
        this.items.add(Map.of("journal_entry_id", 2L, "amount", new BigDecimal("10")));

        final TreasuryReconMatchData match = this.service.retrieveMatch(6L);
        assertThat(match.matchedBy()).isEqualTo(5L);
        assertThat(match.items()).extracting(TreasuryReconMatchData.Item::statementLineId).containsExactly(1L, null);
        assertThat(match.items()).extracting(TreasuryReconMatchData.Item::journalEntryId).containsExactly(null, 2L);
        assertThat(this.service.retrieveMatches(1L, "active")).containsExactly(match);
        StoredEntities.assertRefused("reconciliation.match.not.found", () -> this.service.retrieveMatch(7L));
    }

    @Test
    void noEntriesAreLookedUpWhenNoneAreNamed() {
        assertThat(this.service.matchableEntries(this.storedAccounts.getFirst(), List.of())).isEmpty();
        assertThat(this.entryQueries).isEmpty();
        entry(4, 1, "10");
        assertThat(this.service.matchableEntries(this.storedAccounts.getFirst(), List.of(4L))).hasSize(1);
        assertThat(this.entryQueries.getFirst().getValue("ids")).isEqualTo(List.of(4L));
    }

    private List<Long> ages(final String bucket) {
        return this.service.retrieveUnmatched(1L, bucket).statementLines().stream().map(TreasuryStatementLineData::ageDays).toList();
    }

    private void account(final TreasuryAccountStatus status) {
        final TreasuryAccount account = new TreasuryAccount();
        account.setCode("STANBIC");
        account.setGlAccountId(30L);
        account.setOfficeId(1L);
        account.setCurrencyCode("UGX");
        account.setStatus(status);
        this.accounts.save(account);
    }

    private void statement(final long id, final int fromAge, final int toAge, final String status, final String closing,
            final long unmatched) {
        this.statements.add(Map.of("id", id, "treasury_account_id", 1L, "period_from", TODAY.minusDays(fromAge), "period_to",
                TODAY.minusDays(toAge), "status", status, "closing_balance", new BigDecimal(closing), "unmatched", unmatched));
    }

    private void line(final long id, final int age, final String status) {
        this.lines.add(Map.of("id", id, "transaction_date", TODAY.minusDays(age), "match_status", status));
    }

    private void entry(final long id, final int age, final String amount) {
        this.entries.add(Map.of("id", id, "entry_date", TODAY.minusDays(age), "signed_amount", new BigDecimal(amount)));
    }

    private static List<Map<String, Object>> byId(final List<Map<String, Object>> rows, final SqlParameterSource params) {
        final Object id = ((MapSqlParameterSource) params).getValues().get("id");
        return rows.stream().filter(r -> id == null || id.equals(r.get("id"))).toList();
    }

    private static List<Object> rows(final List<Map<String, Object>> rows, final RowMapper<Object> mapper) throws SQLException {
        final List<Object> mapped = new ArrayList<>();
        for (final Map<String, Object> row : rows) {
            mapped.add(mapper.mapRow(resultSet(row), mapped.size()));
        }
        return mapped;
    }

    /**
     * The columns of one row; a column read by index is the one last found by name, and {@code wasNull} answers for the
     * last read.
     */
    private static ResultSet resultSet(final Map<String, Object> row) {
        final Object[] last = { null };
        final String[] found = { null };
        return mock(ResultSet.class, call -> {
            if ("wasNull".equals(call.getMethod().getName())) {
                return last[0] == null;
            }
            if ("findColumn".equals(call.getMethod().getName())) {
                found[0] = call.getArgument(0);
                return 1;
            }
            final Object value = row.get(call.getArgument(0) instanceof String name ? name : found[0]);
            last[0] = value;
            return switch (call.getMethod().getName()) {
                case "getLong" -> value == null ? 0L : value;
                case "getInt" -> value == null ? 0 : value;
                case "getDate" -> value == null ? null : Date.valueOf((LocalDate) value);
                default -> value;
            };
        });
    }
}
