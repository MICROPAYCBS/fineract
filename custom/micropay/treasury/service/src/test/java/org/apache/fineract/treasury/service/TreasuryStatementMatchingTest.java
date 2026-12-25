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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountStatus;
import org.apache.fineract.treasury.domain.TreasuryEventType;
import org.apache.fineract.treasury.domain.TreasuryJournalEntryRepository;
import org.apache.fineract.treasury.domain.TreasuryLineMatchStatus;
import org.apache.fineract.treasury.domain.TreasuryReconMatch;
import org.apache.fineract.treasury.domain.TreasuryReconMatchItem;
import org.apache.fineract.treasury.domain.TreasuryReconMatchItemRepository;
import org.apache.fineract.treasury.domain.TreasuryReconMatchRepository;
import org.apache.fineract.treasury.domain.TreasuryReconMatchStatus;
import org.apache.fineract.treasury.domain.TreasurySetting;
import org.apache.fineract.treasury.domain.TreasuryStatement;
import org.apache.fineract.treasury.domain.TreasuryStatementFormat;
import org.apache.fineract.treasury.domain.TreasuryStatementFormatRepository;
import org.apache.fineract.treasury.domain.TreasuryStatementLine;
import org.apache.fineract.treasury.domain.TreasuryStatementLineRepository;
import org.apache.fineract.treasury.domain.TreasuryStatementRepository;
import org.apache.fineract.treasury.domain.TreasuryStatementStatus;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.serialization.TreasuryStatementDataValidator;
import org.apache.fineract.treasury.service.TreasuryReferenceDataLookup.GlAccountInfo;
import org.apache.fineract.treasury.statement.TreasuryAutoMatcher.EntryCandidate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** A statement from its automatic matching to reconciled and, when a match is undone, back; and the file formats. */
class TreasuryStatementMatchingTest {

    private static final long IMPORTER = 5L;
    private static final long USER = 7L;
    private static final long BANK_GL = 30L;
    private static final long CHARGES_GL = 77L;
    private static final LocalDate TODAY = LimitFixtures.AS_OF;

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryAccountRepository accounts = mock(TreasuryAccountRepository.class);
    private final TreasuryStatementFormatRepository formats = mock(TreasuryStatementFormatRepository.class);
    private final TreasuryStatementRepository statements = mock(TreasuryStatementRepository.class);
    private final TreasuryStatementLineRepository lines = mock(TreasuryStatementLineRepository.class);
    private final TreasuryReconMatchRepository matches = mock(TreasuryReconMatchRepository.class);
    private final TreasuryReconMatchItemRepository items = mock(TreasuryReconMatchItemRepository.class);
    private final TreasuryReconciliationReadService readService = mock(TreasuryReconciliationReadService.class);
    private final TreasurySettingService settings = mock(TreasurySettingService.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasuryJournalPoster poster = mock(TreasuryJournalPoster.class);
    private final TreasuryJournalEntryRepository journalEntries = mock(TreasuryJournalEntryRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TreasuryReconciliationWriteService service = new TreasuryReconciliationWriteService(this.actor,
            mock(PlatformSecurityContext.class), new TreasuryStatementDataValidator(new FromJsonHelper()), this.accounts, this.formats,
            this.statements, this.lines, this.matches, this.items, this.readService, this.settings, this.lookup, this.poster,
            this.journalEntries, this.jdbc);

    private final TreasurySetting setting = new TreasurySetting();
    private final TreasuryStatement statement = new TreasuryStatement();
    private List<TreasuryStatementLine> storedLines;
    private List<TreasuryReconMatch> storedMatches;
    private List<TreasuryReconMatchItem> storedItems;
    private List<TreasuryStatementFormat> storedFormats;

    @BeforeEach
    void setUp() {
        StoredEntities.setTenant();
        when(this.actor.userId(any())).thenReturn(USER);
        StoredEntities.keep(this.accounts);
        final TreasuryAccount account = new TreasuryAccount();
        account.setCode("STANBIC");
        account.setGlAccountId(BANK_GL);
        account.setOfficeId(1L);
        account.setCurrencyCode("UGX");
        account.setStatus(TreasuryAccountStatus.ACTIVE);
        this.accounts.save(account);
        when(this.settings.settingsFor("UGX")).thenReturn(this.setting);
        StoredEntities.keep(this.statements);
        this.statement.setTreasuryAccountId(1L);
        this.statement.setPeriodFrom(TODAY.minusDays(5));
        this.statement.setPeriodTo(TODAY.minusDays(1));
        this.statement.setStatus(TreasuryStatementStatus.IMPORTED);
        this.statement.setImportedBy(IMPORTER);
        this.statements.save(this.statement);
        this.storedLines = StoredEntities.keep(this.lines);
        when(this.lines.findByStatementIdAndMatchStatusOrderByLineNumberAsc(any(), any()))
                .thenAnswer(call -> this.storedLines.stream().filter(l -> l.getMatchStatus() == call.getArgument(1)).toList());
        when(this.lines.countByStatementIdAndMatchStatus(any(), any()))
                .thenAnswer(call -> this.storedLines.stream().filter(l -> l.getMatchStatus() == call.getArgument(1)).count());
        when(this.lines.findByMatchId(any()))
                .thenAnswer(call -> this.storedLines.stream().filter(l -> call.getArgument(0).equals(l.getMatchId())).toList());
        this.storedMatches = StoredEntities.keep(this.matches);
        this.storedItems = StoredEntities.keep(this.items);
        this.storedFormats = StoredEntities.keep(this.formats);
        when(this.formats.findByCode(anyString()))
                .thenAnswer(call -> this.storedFormats.stream().filter(f -> f.getCode().equals(call.getArgument(0))).findFirst());
        when(this.jdbc.queryForList(anyString(), eq(Long.class), any(), any(), any())).thenReturn(List.of(11L));
        when(this.lookup.findGlAccount(CHARGES_GL)).thenReturn(Optional.of(new GlAccountInfo(CHARGES_GL, 5, 1, false)));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void linesAreMatchedByTheRulesOfTheCurrencyUntilTheStatementIsReconciled() {
        line("100", 3, "DEP-0001");
        line("-40", 3, null);
        line("25", 5, null);
        this.setting.setReconWindowDays(4);
        final List<EntryCandidate> entries = List.of(entry(10, "100", 1, "DEP-0001"), entry(11, "-40", 3, null), entry(12, "25", 2, null));
        when(this.readService.unmatchedEntries(any(), eq(TODAY.minusDays(9)), eq(TODAY.plusDays(3)))).thenReturn(entries);

        this.setting.setReconWindowRule(false);
        Map<String, Object> changes = automatch();
        assertThat(changes).containsEntry("matched", 2).containsEntry("stillUnmatched", 1).containsEntry("status", "IMPORTED")
                .containsEntry("byRule", Map.of("REFERENCE", 1, "SAME_DATE", 1));

        this.setting.setReconWindowRule(true);
        when(this.readService.unmatchedEntries(any(), any(), any())).thenReturn(List.of(entries.get(2)));
        changes = automatch();
        assertThat(changes).containsEntry("matched", 1).containsEntry("stillUnmatched", 0).containsEntry("status", "RECONCILED");
        assertThat(this.storedMatches).hasSize(3).allMatch(m -> m.getMatchedBy() == USER);
        assertThat(this.storedItems).filteredOn(i -> i.getMatchId() == 3L).extracting(TreasuryReconMatchItem::getStatementLineId)
                .containsExactly(3L, null);
        assertThat(this.storedItems).filteredOn(i -> i.getMatchId() == 3L).extracting(TreasuryReconMatchItem::getJournalEntryId)
                .containsExactly(null, 12L);
    }

    @Test
    void anExplainedLineTiesItsOwnEntryAndUndoingItReversesThatEntry() {
        line("-15", 1, "FEE-1");
        when(this.poster.post(eq(TreasuryEventType.STATEMENT_ADJUSTMENT), eq(1L), eq("UGX"), eq(TODAY.minusDays(1)), anyString(),
                eq("FEE-1"), any())).thenReturn("TR-SA-1");
        final List<JournalEntry> posted = List.of(journalEntry(50L, BANK_GL), journalEntry(51L, CHARGES_GL));
        when(this.journalEntries.findUnreversedByTransactionId("TR-SA-1")).thenReturn(posted);

        final Map<String, Object> explained = explain("{\"reasonCode\": \"BANK_CHARGE\", \"glAccountId\": 77}");
        assertThat(explained).containsEntry("matchId", 1L).containsEntry("status", "EXPLAINED");
        assertThat(this.statement.getStatus()).isEqualTo(TreasuryStatementStatus.RECONCILED);
        assertThat(this.storedItems).extracting(TreasuryReconMatchItem::getJournalEntryId).as("the bank side only").containsExactly(null,
                50L);
        StoredEntities.assertRefused("reconciliation.line.already.matched", () -> explain("{\"reasonCode\": \"TIMING\"}"));

        when(this.poster.reverse(eq(TreasuryEventType.STATEMENT_ADJUSTMENT_REVERSAL), eq(1L), eq("TR-SA-1"), eq(TODAY), anyString()))
                .thenReturn("TR-SAX-1");
        final Map<String, Object> undone = unmatch(1L);
        assertThat(undone).containsEntry("adjustmentReversalTransactionId", "TR-SAX-1").containsEntry("lines", 1);
        assertThat(this.statement.getStatus()).isEqualTo(TreasuryStatementStatus.IMPORTED);
        assertThat(this.storedLines.getFirst().getMatchStatus()).isEqualTo(TreasuryLineMatchStatus.UNMATCHED);
        assertThat(this.storedLines.getFirst().getMatchId()).isNull();
        final TreasuryReconMatch kept = this.storedMatches.getFirst();
        assertThat(kept.getStatus()).isEqualTo(TreasuryReconMatchStatus.UNMATCHED);
        assertThat(kept.getUnmatchedBy()).isEqualTo(USER);
        assertThat(kept.getUnmatchReason()).isEqualTo("Booked twice");
        StoredEntities.assertRefused("reconciliation.match.not.active", () -> unmatch(1L));
    }

    @Test
    void undoingAMatchWithoutAnAdjustmentPostsNothing() {
        line("-15", 1, null);
        explain("{\"reasonCode\": \"TIMING\"}");
        assertThat(unmatch(1L)).doesNotContainKey("adjustmentReversalTransactionId");
        verify(this.poster, never()).reverse(any(), anyLong(), any(), any(), any());
        StoredEntities.assertRefused("reconciliation.match.not.found", () -> unmatch(9L));
    }

    @Test
    void whatALineCannotBeExplainedWith() {
        line("-15", 1, null);
        StoredEntities.assertRefused("reconciliation.adjustment.same.gl.account",
                () -> explain("{\"reasonCode\": \"BANK_CHARGE\", \"glAccountId\": 30}"));
        StoredEntities.assertRefused("reconciliation.gl.account.not.found",
                () -> explain("{\"reasonCode\": \"BANK_CHARGE\", \"glAccountId\": 78}"));
        when(this.lookup.findGlAccount(78L)).thenReturn(Optional.of(new GlAccountInfo(78L, 5, 2, false)));
        StoredEntities.assertRefused("reconciliation.gl.account.not.postable",
                () -> explain("{\"reasonCode\": \"BANK_CHARGE\", \"glAccountId\": 78}"));
        when(this.jdbc.queryForList(anyString(), eq(Long.class), any(), any(), any())).thenReturn(List.of());
        StoredEntities.assertRefused("reconciliation.reason.unknown", () -> explain("{\"reasonCode\": \"WHIM\"}"));
        assertThat(this.storedMatches).isEmpty();
    }

    @Test
    void aFormatIsCreatedOnceAndChangesOnlyInWhatIsSent() {
        createFormat("""
                {"code": "bank", "name": "Bank", "formatType": "CSV", "dateColumn": "Date", "dateFormat": "dd/MM/yyyy",
                 "debitColumn": "Debit", "creditColumn": "Credit", "headerRows": 1}""");
        final TreasuryStatementFormat format = this.storedFormats.getFirst();
        assertThat(format.getCode()).isEqualTo("BANK");
        assertThat(format.isActive()).isTrue();
        StoredEntities.assertRefused("statement.format.duplicate.code",
                () -> createFormat("{\"code\": \"BANK\", \"name\": \"Again\", \"formatType\": \"MT940\"}"));

        assertThat(updateFormat(1L, "{\"name\": \"Bank\", \"headerRows\": 2, \"invertAmount\": true, \"active\": false}"))
                .isEqualTo(Map.of("headerRows", 2, "invertAmount", true, "active", false));
        assertThat(format.getDebitColumn()).isEqualTo("Debit");
        assertThat(updateFormat(1L, "{\"headerRows\": 2}")).isNull();
        StoredEntities.assertRefused("statement.format.not.found", () -> updateFormat(9L, "{\"name\": \"X\"}"));
    }

    @Test
    void aCsvFormatNeedsADateAndItsAmounts() {
        StoredEntities.assertRefused("statement.format.no.date.column",
                () -> createFormat("{\"code\": \"A\", \"name\": \"A\", \"formatType\": \"CSV\", \"amountColumn\": \"Amount\"}"));
        StoredEntities.assertRefused("statement.format.no.amount.column", () -> createFormat(
                "{\"code\": \"A\", \"name\": \"A\", \"formatType\": \"CSV\", \"dateColumn\": \"Date\", \"debitColumn\": \"Debit\"}"));
        assertThat(this.storedFormats).isEmpty();
        createFormat("{\"code\": \"A\", \"name\": \"A\", \"formatType\": \"MT940\"}");
        assertThat(this.storedFormats).hasSize(1);
    }

    @Test
    void aClosedAccountOrAnInactiveFormatImportsNothing() {
        final JsonCommand file = JsonCommand.from("{\"treasuryAccountId\": 1, \"formatCode\": \"A\", \"content\": \"eA==\"}");
        StoredEntities.assertRefused("statement.format.not.found", () -> this.service.importStatement(file));
        createFormat("{\"code\": \"A\", \"name\": \"A\", \"formatType\": \"MT940\"}");
        this.storedFormats.getFirst().setActive(false);
        StoredEntities.assertRefused("statement.format.inactive", () -> this.service.importStatement(file));
        this.accounts.findById(1L).orElseThrow().setStatus(TreasuryAccountStatus.CLOSED);
        StoredEntities.assertRefused("statement.account.closed", () -> this.service.importStatement(file));
    }

    private void line(final String amount, final int age, final String reference) {
        final TreasuryStatementLine line = new TreasuryStatementLine();
        line.setStatementId(this.statement.getId());
        line.setTreasuryAccountId(1L);
        line.setAmount(new BigDecimal(amount));
        line.setTransactionDate(TODAY.minusDays(age));
        line.setReference(reference);
        line.setMatchStatus(TreasuryLineMatchStatus.UNMATCHED);
        this.lines.save(line);
    }

    private static EntryCandidate entry(final long id, final String amount, final int age, final String reference) {
        return new EntryCandidate(id, TODAY.minusDays(age), new BigDecimal(amount), "TX" + id, reference);
    }

    private static JournalEntry journalEntry(final Long id, final Long glAccountId) {
        final GLAccount gl = mock(GLAccount.class);
        when(gl.getId()).thenReturn(glAccountId);
        final JournalEntry entry = mock(JournalEntry.class);
        when(entry.getId()).thenReturn(id);
        when(entry.getGlAccount()).thenReturn(gl);
        return entry;
    }

    private Map<String, Object> automatch() {
        return this.service.automatch(1L, JsonCommand.from("{}")).getChanges();
    }

    private Map<String, Object> explain(final String json) {
        return this.service.explainLine(1L, JsonCommand.from(json)).getChanges();
    }

    private Map<String, Object> unmatch(final Long matchId) {
        return this.service.unmatch(matchId, JsonCommand.from("{\"reason\": \"Booked twice\"}")).getChanges();
    }

    private void createFormat(final String json) {
        this.service.createFormat(JsonCommand.from(json));
    }

    private Map<String, Object> updateFormat(final Long id, final String json) {
        return this.service.updateFormat(id, JsonCommand.from(json)).getChanges();
    }
}
