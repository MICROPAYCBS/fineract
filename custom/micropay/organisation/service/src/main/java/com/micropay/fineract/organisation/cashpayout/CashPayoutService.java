/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package com.micropay.fineract.organisation.cashpayout;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.accounting.common.AccountingConstants.FinancialActivity;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccount;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepository;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.teller.domain.CashLegalTenderLine;
import org.apache.fineract.organisation.teller.domain.CashLegalTenderSourceType;
import org.apache.fineract.organisation.teller.domain.Cashier;
import org.apache.fineract.organisation.teller.domain.CashierRepository;
import org.apache.fineract.organisation.teller.domain.CashierTransaction;
import org.apache.fineract.organisation.teller.domain.CashierTransactionRepository;
import org.apache.fineract.organisation.teller.domain.CashierTxnType;
import org.apache.fineract.organisation.teller.exception.CashierNotFoundException;
import org.apache.fineract.organisation.teller.serialization.TellerCommandFromApiJsonDeserializer;
import org.apache.fineract.organisation.teller.service.LegalTenderBreakdownValidator;
import org.apache.fineract.organisation.teller.service.LegalTenderBreakdownWritePlatformService;
import org.apache.fineract.organisation.teller.service.TellerManagementReadPlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cash paid out of a cashier's till for an expense, such as a transport refund. The cash is counted out in notes and
 * coins like a settlement, and posted as: debit the chosen expense account, credit Cash at teller. On the till it is a
 * Cash out transaction, so it shows in the cashier's cash book and lowers the till. Whether a second person approves
 * first is the platform's maker-checker setting for CREATE_CASHPAYOUT.
 */
@Service
@RequiredArgsConstructor
public class CashPayoutService {

    /** No payout with this id. */
    public static class CashPayoutNotFoundException extends AbstractPlatformResourceNotFoundException {

        private static final long serialVersionUID = 1L;

        public CashPayoutNotFoundException(Long id) {
            super("error.msg.cash.payout.not.found", "Cash payout " + id + " does not exist.", id);
        }
    }

    private static final String TXN_AMOUNT = "txnAmount";
    private static final String TXN_DATE = "txnDate";
    private static final String TXN_NOTE = "txnNote";
    private static final String CURRENCY_CODE = "currencyCode";
    private static final String GL_ACCOUNT_ID = "glAccountId";
    private static final String PAYEE = "payee";
    private static final String REFERENCE = "reference";
    private static final String PAYER = "payer";
    private static final List<Integer> PAYIN_ACCOUNT_TYPES = List.of(GLAccountType.INCOME.getValue(), GLAccountType.ASSET.getValue(),
            GLAccountType.LIABILITY.getValue());

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;
    private final FromJsonHelper fromJsonHelper;
    private final CashierRepository cashierRepository;
    private final CashierTransactionRepository cashierTxnRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final FinancialActivityAccountRepository financialActivityAccounts;
    private final GLAccountRepositoryWrapper glAccounts;
    private final TellerManagementReadPlatformService tellerReadService;
    private final TellerCommandFromApiJsonDeserializer tellerDeserializer;
    private final LegalTenderBreakdownValidator legalTenderValidator;
    private final LegalTenderBreakdownWritePlatformService legalTenderWriteService;

    // ---- Reading

    public Map<String, Object> list(Long cashierId, Long tellerId, int offset, int limit) {
        return list(CashPayoutConstants.DIRECTION_OUT, cashierId, tellerId, offset, limit);
    }

    /** Payouts (OUT) or pay-ins (IN), newest first. */
    public Map<String, Object> list(String direction, Long cashierId, Long tellerId, int offset, int limit) {
        final AppUser user = context.authenticatedUser();
        final StringBuilder where = new StringBuilder(" WHERE o.hierarchy LIKE ? AND p.direction = ?");
        final List<Object> args = new ArrayList<>();
        args.add(hierarchy(user) + "%");
        args.add(direction);
        if (!canReadAll(user, direction)) {
            where.append(" AND p.created_by = ?");
            args.add(user.getId());
        }
        if (cashierId != null) {
            where.append(" AND p.cashier_id = ?");
            args.add(cashierId);
        }
        if (tellerId != null) {
            where.append(" AND p.teller_id = ?");
            args.add(tellerId);
        }
        final Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_cashier_cash_payout p JOIN m_office o ON o.id = p.office_id" + where, Long.class, args.toArray());
        final List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(limit);
        pageArgs.add(offset);
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total == null ? 0 : total);
        result.put("items", rows(PAYOUT_SQL + where + " ORDER BY p.id DESC LIMIT ? OFFSET ?", pageArgs.toArray()));
        return result;
    }

    public Map<String, Object> one(Long payoutId) {
        return one(CashPayoutConstants.DIRECTION_OUT, payoutId);
    }

    public Map<String, Object> one(String direction, Long payoutId) {
        final AppUser user = context.authenticatedUser();
        final List<Object> args = new ArrayList<>(List.of(payoutId, hierarchy(user) + "%", direction));
        String sql = PAYOUT_SQL + " WHERE p.id = ? AND o.hierarchy LIKE ? AND p.direction = ?";
        if (!canReadAll(user, direction)) {
            sql += " AND p.created_by = ?";
            args.add(user.getId());
        }
        final List<Map<String, Object>> rows = rows(sql, args.toArray());
        if (rows.isEmpty()) {
            throw new CashPayoutNotFoundException(payoutId);
        }
        return rows.get(0);
    }

    /**
     * The expense accounts a payout can be posted to: enabled detail accounts that take manual entries, and that are
     * not mapped to a financial activity. For whoever may pay out, who may not be allowed to read the chart of
     * accounts.
     */
    public List<Map<String, Object>> expenseAccounts() {
        final AppUser user = context.authenticatedUser();
        if (user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "CREATE_CASHPAYOUT", "READ_GLACCOUNT")) {
            throw new NoAuthorizationException("User has no authority to list the accounts for a cash payout.");
        }
        return rows("SELECT g.id, g.name, g.gl_code FROM acc_gl_account g WHERE g.classification_enum = ? AND g.account_usage = 1 "
                + "AND g.disabled = false AND g.manual_journal_entries_allowed = true "
                + "AND NOT EXISTS (SELECT 1 FROM acc_gl_financial_activity_account f WHERE f.gl_account_id = g.id) ORDER BY g.gl_code",
                GLAccountType.EXPENSE.getValue());
    }

    /**
     * The accounts a pay-in can be credited: income, asset and liability accounts (fees, a staff advance repaid, cash
     * held for someone) that are enabled detail accounts taking manual entries and not mapped to a financial activity,
     * so never the vault, a till or another account the system posts to itself.
     */
    public List<Map<String, Object>> payInAccounts() {
        final AppUser user = context.authenticatedUser();
        if (user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", "CREATE_CASHPAYIN", "READ_GLACCOUNT")) {
            throw new NoAuthorizationException("User has no authority to list the accounts for a cash pay-in.");
        }
        return rows("SELECT g.id, g.name, g.gl_code, g.classification_enum AS account_type FROM acc_gl_account g "
                + "WHERE g.classification_enum IN (?, ?, ?) AND g.account_usage = 1 "
                + "AND g.disabled = false AND g.manual_journal_entries_allowed = true "
                + "AND NOT EXISTS (SELECT 1 FROM acc_gl_financial_activity_account f WHERE f.gl_account_id = g.id) "
                // A loan or savings control account would drift from its customer accounts
                + "AND (g.classification_enum = ? OR NOT EXISTS (SELECT 1 FROM acc_product_mapping m WHERE m.gl_account_id = g.id)) "
                + "ORDER BY g.gl_code", GLAccountType.INCOME.getValue(), GLAccountType.ASSET.getValue(), GLAccountType.LIABILITY.getValue(),
                GLAccountType.INCOME.getValue());
    }

    // ---- Command

    /**
     * Pays cash out of the till against an expense account. Under maker-checker this runs once for the maker (and is
     * rolled back) and again when the checker approves; the till is checked each time, so an approval never takes the
     * till below zero.
     */
    @Transactional
    public CommandProcessingResult payOut(Long cashierId, JsonCommand command) {
        return post(cashierId, command, false);
    }

    /**
     * Receives cash into the till against an income, asset or liability account: debit Cash at teller, credit the
     * account. A Cash in transaction on the till. Whether a second person approves first is the maker-checker setting
     * for CREATE_CASHPAYIN.
     */
    @Transactional
    public CommandProcessingResult payIn(Long cashierId, JsonCommand command) {
        return post(cashierId, command, true);
    }

    private CommandProcessingResult post(Long cashierId, JsonCommand command, boolean in) {
        final String party = in ? PAYER : PAYEE;
        final String resource = in ? "cash.payin" : "cash.payout";
        final AppUser user = context.authenticatedUser();
        final Cashier cashier = cashierRepository.findById(cashierId).orElseThrow(() -> new CashierNotFoundException(cashierId));
        final Office office = cashier.getTeller().getOffice();
        requireInScope(user, office);
        // Serialise cash movements on one till
        jdbcTemplate.queryForList("SELECT id FROM m_cashiers WHERE id = ? FOR UPDATE", Long.class, cashierId);

        // The cash part is a cashier transaction body, which the teller module validates; the rest is ours
        final JsonObject body = JsonParser.parseString(StringUtils.isBlank(command.json()) ? "{}" : command.json()).getAsJsonObject();
        final Long glAccountId = longOf(body, GL_ACCOUNT_ID);
        final String payee = stringOf(body, party);
        final String reference = stringOf(body, REFERENCE);
        body.remove(GL_ACCOUNT_ID);
        body.remove(party);
        body.remove(REFERENCE);
        final String cashJson = body.toString();
        final JsonCommand cashCommand = JsonCommand.from(cashJson, fromJsonHelper.parse(cashJson), fromJsonHelper, null, cashierId, null,
                null, null, null, null, null, null, null, null, null, null, null);

        tellerDeserializer.validateForCashTxnForCashier(cashJson);
        final String currencyCode = StringUtils.trimToNull(cashCommand.stringValueOfParameterNamed(CURRENCY_CODE));
        final BigDecimal amount = cashCommand.bigDecimalValueOfParameterNamed(TXN_AMOUNT);
        final LocalDate txnDate = cashCommand.localDateValueOfParameterNamed(TXN_DATE);
        final String reason = StringUtils.trimToNull(cashCommand.stringValueOfParameterNamed(TXN_NOTE));
        final DataValidatorBuilder validator = new DataValidatorBuilder(new ArrayList<>()).resource(resource);
        validator.reset().parameter(CURRENCY_CODE).value(currencyCode).notBlank();
        validator.reset().parameter(TXN_AMOUNT).value(amount).notNull().positiveAmount();
        validator.reset().parameter(TXN_DATE).value(txnDate).notNull();
        validator.reset().parameter(GL_ACCOUNT_ID).value(glAccountId).notNull().integerGreaterThanZero();
        validator.reset().parameter(party).value(payee).notBlank().notExceedingLengthOf(CashPayoutConstants.PAYEE_MAX_LENGTH);
        validator.reset().parameter(TXN_NOTE).value(reason).notBlank().notExceedingLengthOf(CashPayoutConstants.TEXT_MAX_LENGTH);
        validator.reset().parameter(REFERENCE).value(reference).ignoreIfNull()
                .notExceedingLengthOf(CashPayoutConstants.REFERENCE_MAX_LENGTH);
        validator.throwValidationErrors();

        final List<CashLegalTenderLine> lines = legalTenderValidator.validateAndBuildLinesRequired(cashCommand, currencyCode, amount,
                CashLegalTenderSourceType.CASHIER_TXN, null);

        final GLAccount account = glAccounts.findOneWithNotFoundDetection(glAccountId);
        if (in) {
            if (!PAYIN_ACCOUNT_TYPES.contains(account.getType())) {
                throw new GeneralPlatformDomainRuleException("error.msg.cash.payin.account.wrong.type",
                        "Choose an income, asset or liability account for the pay-in.", glAccountId);
            }
            final Integer mapped = jdbcTemplate.queryForObject(
                    "SELECT (SELECT COUNT(*) FROM acc_gl_financial_activity_account WHERE gl_account_id = ?) + CASE WHEN ? THEN 0 "
                            + "ELSE (SELECT COUNT(*) FROM acc_product_mapping WHERE gl_account_id = ?) END",
                    Integer.class, glAccountId, GLAccountType.INCOME.getValue().equals(account.getType()), glAccountId);
            if (mapped != null && mapped > 0) {
                throw new GeneralPlatformDomainRuleException("error.msg.cash.payin.account.mapped", "The account " + account.getName()
                        + " is used by the system for its own postings, such as a vault, a till or a loan or savings product. Choose another account.",
                        glAccountId);
            }
        } else if (!GLAccountType.EXPENSE.getValue().equals(account.getType())) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.payout.account.not.expense",
                    "Choose an expense account for the payout.", glAccountId);
        }
        if (account.isHeaderAccount() || account.isDisabled() || !account.isManualEntriesAllowed()) {
            throw new GeneralPlatformDomainRuleException("error.msg." + resource + ".account.not.usable",
                    "The account " + account.getName() + " cannot take postings. Choose an enabled detail account.", glAccountId);
        }
        if (!in) {
            final BigDecimal inTill = tellerReadService.retrieveCashierNetCash(cashierId, currencyCode);
            if (amount.compareTo(inTill) > 0) {
                throw new GeneralPlatformDomainRuleException("error.msg.cash.payout.insufficient.cash",
                        "The till holds only " + inTill.stripTrailingZeros().toPlainString() + " " + currencyCode + ".", cashierId);
            }
        }
        final GLAccount tellerCash = requireAccount(FinancialActivity.CASH_AT_TELLER);

        // Under maker-checker the person who asked is the maker, and the user running this is the checker
        final Long makerId = makerOf(command);
        final boolean checked = makerId != null && !makerId.equals(user.getId());
        final Timestamp now = now();
        jdbcTemplate.update(
                "INSERT INTO m_cashier_cash_payout (direction, cashier_id, teller_id, office_id, staff_id, currency_code, txn_date, "
                        + "amount, gl_account_id, payee, reason, reference, request_json, created_by, created_on_utc, approved_by, "
                        + "approved_on_utc) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                in ? CashPayoutConstants.DIRECTION_IN : CashPayoutConstants.DIRECTION_OUT, cashierId, cashier.getTeller().getId(),
                office.getId(), cashier.getStaff().getId(), currencyCode, sqlDate(txnDate), amount, account.getId(), payee, reason,
                reference, cashJson, checked ? makerId : user.getId(), now, checked ? user.getId() : null, checked ? now : null);
        final Long payoutId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM m_cashier_cash_payout WHERE cashier_id = ?", Long.class,
                cashierId);

        final String note = StringUtils.left(
                in ? "Pay in " + payoutId + " from " + payee + ": " + reason : "Pay out " + payoutId + " to " + payee + ": " + reason,
                CashPayoutConstants.TEXT_MAX_LENGTH);
        final CashierTransaction txn = new CashierTransaction().setCashier(cashier)
                .setTxnType(in ? CashierTxnType.INWARD_CASH_TXN.getId() : CashierTxnType.OUTWARD_CASH_TXN.getId()).setTxnAmount(amount)
                .setTxnDate(txnDate).setTxnNote(note)
                .setEntityType(in ? CashPayoutConstants.PAYIN_CASHIER_TXN_ENTITY_TYPE : CashPayoutConstants.CASHIER_TXN_ENTITY_TYPE)
                .setEntityId(payoutId).setCurrencyCode(currencyCode);
        cashierTxnRepository.saveAndFlush(txn);
        for (CashLegalTenderLine line : lines) {
            line.setSourceId(txn.getId());
        }
        legalTenderWriteService.saveLines(lines);

        final String journalId = in ? journal(user, office, tellerCash, account, currencyCode, txnDate, amount, note, reference)
                : journal(user, office, account, tellerCash, currencyCode, txnDate, amount, note, reference);
        jdbcTemplate.update("UPDATE m_cashier_cash_payout SET cashier_txn_id = ?, journal_transaction_id = ? WHERE id = ?", txn.getId(),
                journalId, payoutId);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("amount", amount);
        changes.put(party, payee);
        changes.put("glAccountId", account.getId());
        changes.put("cashierTransactionId", txn.getId());
        changes.put("journalTransactionId", journalId);
        // The entity stays the cashier: under maker-checker the approval replays the command against it
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withOfficeId(office.getId()).withEntityId(cashierId)
                .withSubEntityId(payoutId).with(changes).build();
    }

    // ---- Helpers

    /** Who submitted this command, when it went through maker-checker. Null when it is being run directly. */
    private Long makerOf(JsonCommand command) {
        if (command.commandId() == null) {
            return null;
        }
        final List<Long> makers = jdbcTemplate.queryForList("SELECT maker_id FROM m_portfolio_command_source WHERE id = ?", Long.class,
                command.commandId());
        return makers.isEmpty() ? null : makers.get(0);
    }

    /** One balanced entry in the cashier's office. Returns its transaction id. */
    private String journal(AppUser user, Office office, GLAccount debit, GLAccount credit, String currencyCode, LocalDate date,
            BigDecimal amount, String description, String reference) {
        final String unique = String.valueOf(System.currentTimeMillis()) + user.getId() + office.getId();
        final String transactionId = Long.toHexString(Long.parseLong(unique));
        journalEntryRepository.saveAndFlush(JournalEntry.createNew(office, null, debit, currencyCode, transactionId, false, date,
                JournalEntryType.DEBIT, amount, description, null, null, reference, null, null, null, null));
        journalEntryRepository.saveAndFlush(JournalEntry.createNew(office, null, credit, currencyCode, transactionId, false, date,
                JournalEntryType.CREDIT, amount, description, null, null, reference, null, null, null, null));
        return transactionId;
    }

    private GLAccount requireAccount(FinancialActivity activity) {
        final FinancialActivityAccount account = financialActivityAccounts.findByFinancialActivityType(activity.getValue());
        if (account == null) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.payout.account.not.mapped", "No account is mapped for "
                    + activity.toString().toLowerCase(Locale.ROOT) + ". Map one under financial activity mappings first.",
                    activity.getCode());
        }
        return account.getGlAccount();
    }

    private void requireInScope(AppUser user, Office office) {
        if (office == null || !StringUtils.startsWith(office.getHierarchy(), hierarchy(user))) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.payout.office.out.of.scope",
                    "This cashier belongs to an office you do not have access to.");
        }
    }

    private static Long longOf(JsonObject body, String name) {
        if (!body.has(name) || body.get(name).isJsonNull()) {
            return null;
        }
        try {
            return body.get(name).getAsLong();
        } catch (NumberFormatException | UnsupportedOperationException e) {
            return null;
        }
    }

    private static String stringOf(JsonObject body, String name) {
        if (!body.has(name) || body.get(name).isJsonNull()) {
            return null;
        }
        return StringUtils.trimToNull(body.get(name).getAsString());
    }

    private static String hierarchy(AppUser user) {
        return user.getOffice() == null ? "." : user.getOffice().getHierarchy();
    }

    private static boolean canReadAll(AppUser user, String direction) {
        return !user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ",
                CashPayoutConstants.DIRECTION_IN.equals(direction) ? CashPayoutConstants.PAYIN_READ_PERMISSION
                        : CashPayoutConstants.READ_PERMISSION);
    }

    /** Rows with camelCase keys, ISO dates and the counted denominations parsed back out of the stored request. */
    private List<Map<String, Object>> rows(String sql, Object... args) {
        final List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> raw : jdbcTemplate.queryForList(sql, args)) {
            final Map<String, Object> row = new LinkedHashMap<>();
            raw.forEach((key, value) -> row.put(camel(key), plain(value)));
            final Object request = row.remove("requestJson");
            if (request != null) {
                row.put("legalTenderLines", JsonParser.parseString(request.toString()).getAsJsonObject().get("legalTenderLines"));
            }
            rows.add(row);
        }
        return rows;
    }

    private static String camel(String column) {
        final StringBuilder name = new StringBuilder();
        boolean upper = false;
        for (char c : column.toLowerCase(Locale.ROOT).toCharArray()) {
            if (c == '_') {
                upper = true;
            } else {
                name.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return name.toString();
    }

    private static Object plain(Object value) {
        if (value instanceof Timestamp t) {
            return t.toLocalDateTime().toString();
        }
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        if (value instanceof java.time.temporal.Temporal t) {
            return t.toString();
        }
        return value;
    }

    private static Timestamp now() {
        return Timestamp.valueOf(DateUtils.getAuditLocalDateTime());
    }

    private static java.sql.Date sqlDate(LocalDate date) {
        return date == null ? null : java.sql.Date.valueOf(date);
    }

    private static final String PAYOUT_SQL = "SELECT p.id, p.direction, p.cashier_id, p.teller_id, t.name AS teller_name, p.office_id, "
            + "o.name AS office_name, p.staff_id, s.display_name AS cashier_name, p.currency_code, p.txn_date, p.amount, "
            + "p.gl_account_id, g.name AS gl_account_name, g.gl_code AS gl_account_code, p.payee, p.reason, p.reference, "
            + "p.request_json, p.created_by AS created_by_id, cu.username AS created_by, p.created_on_utc AS created_on, "
            + "au.username AS approved_by, p.approved_on_utc AS approved_on, p.cashier_txn_id, p.journal_transaction_id "
            + "FROM m_cashier_cash_payout p JOIN m_office o ON o.id = p.office_id LEFT JOIN m_tellers t ON t.id = p.teller_id "
            + "LEFT JOIN m_staff s ON s.id = p.staff_id LEFT JOIN acc_gl_account g ON g.id = p.gl_account_id "
            + "LEFT JOIN m_appuser cu ON cu.id = p.created_by LEFT JOIN m_appuser au ON au.id = p.approved_by";
}
