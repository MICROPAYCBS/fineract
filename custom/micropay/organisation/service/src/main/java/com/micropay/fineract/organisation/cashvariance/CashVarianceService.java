/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.cashvariance;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.micropay.fineract.organisation.service.TillPostingDates;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.fineract.accounting.common.AccountingConstants.FinancialActivity;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccount;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepository;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepositoryWrapper;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.teller.domain.CashLegalTenderSourceType;
import org.apache.fineract.organisation.teller.domain.Cashier;
import org.apache.fineract.organisation.teller.domain.CashierRepository;
import org.apache.fineract.organisation.teller.domain.CashierTransaction;
import org.apache.fineract.organisation.teller.domain.CashierTransactionRepository;
import org.apache.fineract.organisation.teller.domain.CashierTxnType;
import org.apache.fineract.organisation.teller.exception.CashierNotFoundException;
import org.apache.fineract.organisation.teller.serialization.TellerCommandFromApiJsonDeserializer;
import org.apache.fineract.organisation.teller.service.LegalTenderBreakdownValidator;
import org.apache.fineract.organisation.teller.service.TellerManagementReadPlatformService;
import org.apache.fineract.organisation.teller.service.TellerWritePlatformService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Close-of-day cash count for a cashier, and what happens when the count does not match the till.
 *
 * The cashier declares the cash counted. A count equal to the till's net cash is an ordinary settlement. A different
 * count is a shortage or an overage: the counted cash is settled to the vault and the difference is posted as a cashier
 * transaction, so the till ends at zero. Whether a second person approves first is the platform's maker-checker setting
 * for the command, like any other:
 * <ul>
 * <li>shortage: debit Cashier shortages (a receivable from the cashier), credit Cash at teller;</li>
 * <li>overage: debit Cash at teller, credit Cashier overages (held until its owner is known).</li>
 * </ul>
 * An approved shortage stays outstanding against the cashier until it is recovered or written off; an approved overage
 * until it is cleared.
 */
@Service
@RequiredArgsConstructor
public class CashVarianceService {

    /** No shortage or overage with this id. */
    public static class CashVarianceNotFoundException extends AbstractPlatformResourceNotFoundException {

        private static final long serialVersionUID = 1L;

        public CashVarianceNotFoundException(Long id) {
            super("error.msg.cash.variance.not.found", "Cash variance " + id + " does not exist.", id);
        }
    }

    private static final String TXN_AMOUNT = "txnAmount";
    private static final String TXN_DATE = "txnDate";
    private static final String TXN_NOTE = "txnNote";
    private static final String CURRENCY_CODE = "currencyCode";
    private static final String AMOUNT = "amount";
    private static final String GL_ACCOUNT_ID = "glAccountId";
    private static final String NOTE = "note";
    private static final String EXPECTED_AMOUNT = "expectedAmount";
    private static final Set<String> STATUSES = Set.of(CashVarianceConstants.STATUS_PENDING, CashVarianceConstants.STATUS_APPROVED,
            CashVarianceConstants.STATUS_REJECTED, CashVarianceConstants.STATUS_CLEARED);

    private final JdbcTemplate jdbcTemplate;
    private final PlatformSecurityContext context;
    private final FromJsonHelper fromJsonHelper;
    private final CashierRepository cashierRepository;
    private final CashierTransactionRepository cashierTxnRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final FinancialActivityAccountRepository financialActivityAccounts;
    private final GLAccountRepositoryWrapper glAccounts;
    private final TellerManagementReadPlatformService tellerReadService;
    private final TellerWritePlatformService tellerWriteService;
    private final TellerCommandFromApiJsonDeserializer tellerDeserializer;
    private final LegalTenderBreakdownValidator legalTenderValidator;
    private final TillPostingDates postingDates;

    // ---- Reading

    public Map<String, Object> list(String status, String type, Long cashierId, Long tellerId, int offset, int limit) {
        final AppUser user = context.authenticatedUser();
        final StringBuilder where = new StringBuilder(" WHERE o.hierarchy LIKE ?");
        final List<Object> args = new ArrayList<>();
        args.add(hierarchy(user) + "%");
        if (!canReadAll(user)) {
            where.append(" AND v.declared_by = ?");
            args.add(user.getId());
        }
        if (StringUtils.isNotBlank(status)) {
            final List<String> statuses = new ArrayList<>();
            for (String s : StringUtils.split(status, ',')) {
                final String value = s.trim().toUpperCase(Locale.ROOT);
                if (STATUSES.contains(value)) {
                    statuses.add(value);
                }
            }
            if (!statuses.isEmpty()) {
                where.append(" AND v.status IN (").append(String.join(",", statuses.stream().map(s -> "?").toList())).append(")");
                args.addAll(statuses);
            }
        }
        if (StringUtils.isNotBlank(type)) {
            where.append(" AND v.variance_type = ?");
            args.add(type.trim().toUpperCase(Locale.ROOT));
        }
        if (cashierId != null) {
            where.append(" AND v.cashier_id = ?");
            args.add(cashierId);
        }
        if (tellerId != null) {
            where.append(" AND v.teller_id = ?");
            args.add(tellerId);
        }
        final Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_cashier_cash_variance v JOIN m_office o ON o.id = v.office_id" + where, Long.class, args.toArray());
        final List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(limit);
        pageArgs.add(offset);
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total == null ? 0 : total);
        result.put("items", rows(VARIANCE_SQL + where + " ORDER BY v.id DESC LIMIT ? OFFSET ?", pageArgs.toArray()));
        return result;
    }

    public Map<String, Object> one(Long varianceId) {
        final AppUser user = context.authenticatedUser();
        final List<Object> args = new ArrayList<>(List.of(varianceId, hierarchy(user) + "%"));
        String sql = VARIANCE_SQL + " WHERE v.id = ? AND o.hierarchy LIKE ?";
        if (!canReadAll(user)) {
            sql += " AND v.declared_by = ?";
            args.add(user.getId());
        }
        final List<Map<String, Object>> rows = rows(sql, args.toArray());
        if (rows.isEmpty()) {
            throw new CashVarianceNotFoundException(varianceId);
        }
        final Map<String, Object> row = rows.get(0);
        row.put("resolutions",
                rows("SELECT r.id, r.resolution_type, r.amount, r.txn_date, r.note, r.gl_account_id, g.name AS gl_account_name, "
                        + "g.gl_code AS gl_account_code, r.journal_transaction_id, r.created_on_utc AS created_on, u.username AS created_by "
                        + "FROM m_cashier_cash_variance_resolution r LEFT JOIN acc_gl_account g ON g.id = r.gl_account_id "
                        + "LEFT JOIN m_appuser u ON u.id = r.created_by WHERE r.variance_id = ? ORDER BY r.id", varianceId));
        return row;
    }

    /** For the audit record: fails before the command is logged when the id does not exist. */
    public void requireExists(Long varianceId) {
        final Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM m_cashier_cash_variance WHERE id = ?", Long.class, varianceId);
        if (count == null || count == 0) {
            throw new CashVarianceNotFoundException(varianceId);
        }
    }

    // ---- Commands

    /**
     * The cashier's close-of-day count. Equal to the till: an ordinary settlement. Different: the counted cash is
     * settled, the shortage or overage is posted and it stays outstanding until recovered, written off or cleared.
     *
     * Whether a second person must approve is the platform's maker-checker setting for DECLARE_CASHVARIANCE, not this
     * module's business. Under maker-checker this runs once for the maker (and is rolled back) and again when the
     * checker approves. The optional expectedAmount is the till balance the cashier saw: if the till has moved since,
     * the close is refused, so a checker never approves a different shortage from the one declared.
     */
    @Transactional
    public CommandProcessingResult close(Long cashierId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final Cashier cashier = cashierRepository.findById(cashierId).orElseThrow(() -> new CashierNotFoundException(cashierId));
        final Office office = cashier.getTeller().getOffice();
        requireInScope(user, office);
        // Serialise closes of one till
        jdbcTemplate.queryForList("SELECT id FROM m_cashiers WHERE id = ? FOR UPDATE", Long.class, cashierId);

        // The settle body is what the teller module validates and replays; expectedAmount is ours alone
        final JsonObject body = JsonParser.parseString(StringUtils.isBlank(command.json()) ? "{}" : command.json()).getAsJsonObject();
        final BigDecimal declaredExpected = expectedAmount(body);
        body.remove(EXPECTED_AMOUNT);
        final String settleJson = body.toString();
        final JsonCommand settleCommand = JsonCommand.from(settleJson, fromJsonHelper.parse(settleJson), fromJsonHelper, null,
                cashier.getTeller().getId(), cashierId, null, null, null, null, null, null, null, null, null, null, null);

        tellerDeserializer.validateForCashTxnForCashier(settleJson);
        final String currencyCode = StringUtils.trimToNull(settleCommand.stringValueOfParameterNamed(CURRENCY_CODE));
        final BigDecimal counted = settleCommand.bigDecimalValueOfParameterNamed(TXN_AMOUNT);
        final LocalDate txnDate = settleCommand.localDateValueOfParameterNamed(TXN_DATE);
        final String reason = StringUtils.trimToNull(settleCommand.stringValueOfParameterNamed(TXN_NOTE));
        final DataValidatorBuilder validator = new DataValidatorBuilder(new ArrayList<>()).resource("cash.variance.close");
        validator.reset().parameter(CURRENCY_CODE).value(currencyCode).notBlank();
        validator.reset().parameter(TXN_AMOUNT).value(counted).notNull().zeroOrPositiveAmount();
        validator.throwValidationErrors();
        postingDates.requireOpen(office, txnDate);
        if (counted.signum() > 0) {
            // Checks the counted denominations add up; the lines themselves are saved when the cash is settled
            legalTenderValidator.validateAndBuildLinesRequired(settleCommand, currencyCode, counted, CashLegalTenderSourceType.CASHIER_TXN,
                    null);
        }

        final BigDecimal expected = tellerReadService.retrieveCashierNetCash(cashierId, currencyCode);
        if (declaredExpected != null && declaredExpected.compareTo(expected) != 0) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.variance.till.changed",
                    "The till has changed since this count was made. Reject it if it is waiting for approval, and count again.", cashierId);
        }
        final int difference = counted.compareTo(expected);
        if (difference == 0) {
            if (counted.signum() == 0) {
                throw new GeneralPlatformDomainRuleException("error.msg.cash.variance.nothing.to.close",
                        "The till is empty and no cash was counted, so there is nothing to close.", cashierId);
            }
            final CommandProcessingResult settled = tellerWriteService.settleCashFromCashier(cashierId, settleCommand);
            final Map<String, Object> changes = new LinkedHashMap<>();
            changes.put("status", "SETTLED");
            changes.put("expectedAmount", expected);
            changes.put("countedAmount", counted);
            changes.put("settleTransactionId", settled.getSubResourceId());
            return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withOfficeId(office.getId())
                    .withEntityId(cashierId).with(changes).build();
        }

        final boolean shortage = difference < 0;
        final String type = shortage ? CashVarianceConstants.TYPE_SHORTAGE : CashVarianceConstants.TYPE_OVERAGE;
        validator.reset().parameter(TXN_NOTE).value(reason).notBlank().notExceedingLengthOf(CashVarianceConstants.TEXT_MAX_LENGTH);
        validator.throwValidationErrors();
        final GLAccount tellerCash = requireAccount(FinancialActivity.CASH_AT_TELLER);
        final GLAccount varianceAccount = varianceAccount(type);
        final BigDecimal variance = counted.subtract(expected).abs();

        // Under maker-checker the person who counted is the maker, and the user running this is the checker
        final Long makerId = makerOf(command);
        final boolean checked = makerId != null && !makerId.equals(user.getId());
        final Timestamp now = now();
        jdbcTemplate.update(
                "INSERT INTO m_cashier_cash_variance (cashier_id, teller_id, office_id, staff_id, currency_code, txn_date, expected_amount, "
                        + "counted_amount, variance_amount, outstanding_amount, variance_type, status, reason, request_json, declared_by, "
                        + "declared_on_utc, decided_by, decided_on_utc, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)",
                cashierId, cashier.getTeller().getId(), office.getId(), cashier.getStaff().getId(), currencyCode, sqlDate(txnDate),
                expected, counted, variance, variance, type, CashVarianceConstants.STATUS_APPROVED, reason, settleJson,
                checked ? makerId : user.getId(), now, checked ? user.getId() : null, checked ? now : null);
        final Long varianceId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM m_cashier_cash_variance WHERE cashier_id = ?", Long.class,
                cashierId);

        final String txnNote = StringUtils.left((shortage ? "Shortage" : "Overage") + " at close, count " + varianceId + ": " + reason,
                CashVarianceConstants.TEXT_MAX_LENGTH);
        Long settleTxnId = null;
        final Long varianceTxnId;
        final String journalId;
        if (shortage) {
            if (counted.signum() > 0) {
                settleTxnId = tellerWriteService.settleCashFromCashier(cashierId, settleCommand).getSubResourceId();
            }
            varianceTxnId = cashierTxn(cashier, CashierTxnType.SHORTAGE, variance, currencyCode, txnDate, txnNote, varianceId);
            journalId = journal(office, varianceAccount, tellerCash, currencyCode, txnDate, variance, txnNote);
        } else {
            // The overage goes onto the till first, so that the whole count can be settled
            varianceTxnId = cashierTxn(cashier, CashierTxnType.OVERAGE, variance, currencyCode, txnDate, txnNote, varianceId);
            journalId = journal(office, tellerCash, varianceAccount, currencyCode, txnDate, variance, txnNote);
            settleTxnId = tellerWriteService.settleCashFromCashier(cashierId, settleCommand).getSubResourceId();
        }
        jdbcTemplate.update(
                "UPDATE m_cashier_cash_variance SET settle_txn_id = ?, variance_txn_id = ?, journal_transaction_id = ? WHERE id = ?",
                settleTxnId, varianceTxnId, journalId, varianceId);

        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", CashVarianceConstants.STATUS_APPROVED);
        changes.put("varianceType", type);
        changes.put("expectedAmount", expected);
        changes.put("countedAmount", counted);
        changes.put("varianceAmount", variance);
        // The entity stays the cashier: under maker-checker the approval replays the command against it
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withOfficeId(office.getId()).withEntityId(cashierId)
                .withSubEntityId(varianceId).with(changes).build();
    }

    /** Who submitted this command, when it went through maker-checker. Null when it is being run directly. */
    private Long makerOf(JsonCommand command) {
        if (command.commandId() == null) {
            return null;
        }
        final List<Long> makers = jdbcTemplate.queryForList("SELECT maker_id FROM m_portfolio_command_source WHERE id = ?", Long.class,
                command.commandId());
        return makers.isEmpty() ? null : makers.get(0);
    }

    /**
     * Posts money against an approved shortage (RECOVER, WRITEOFF) or overage (CLEAR). Part amounts are allowed; the
     * variance is cleared when nothing is outstanding.
     */
    @Transactional
    public CommandProcessingResult resolve(Long varianceId, String action, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final String json = StringUtils.isBlank(command.json()) ? "{}" : command.json();
        fromJsonHelper.checkForUnsupportedParameters(new TypeToken<Map<String, Object>>() {}.getType(), json,
                Set.of(AMOUNT, TXN_DATE, GL_ACCOUNT_ID, NOTE, "dateFormat", "locale"));
        final JsonElement element = fromJsonHelper.parse(json);
        final BigDecimal amount = fromJsonHelper.extractBigDecimalWithLocaleNamed(AMOUNT, element);
        final LocalDate txnDate = fromJsonHelper.extractLocalDateNamed(TXN_DATE, element);
        final Long glAccountId = fromJsonHelper.extractLongNamed(GL_ACCOUNT_ID, element);
        final String note = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(NOTE, element));
        final boolean recover = CashVarianceConstants.RECOVER.equals(action);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors)
                .resource("cash.variance." + action.toLowerCase(Locale.ROOT));
        validator.reset().parameter(AMOUNT).value(amount).notNull().positiveAmount();
        validator.reset().parameter(TXN_DATE).value(txnDate).notNull();
        if (recover) {
            validator.reset().parameter(NOTE).value(note).ignoreIfNull().notExceedingLengthOf(CashVarianceConstants.TEXT_MAX_LENGTH);
        } else {
            validator.reset().parameter(GL_ACCOUNT_ID).value(glAccountId).notNull().integerGreaterThanZero();
            validator.reset().parameter(NOTE).value(note).notBlank().notExceedingLengthOf(CashVarianceConstants.TEXT_MAX_LENGTH);
        }
        validator.throwValidationErrors();

        final Map<String, Object> row = lock(varianceId, CashVarianceConstants.STATUS_APPROVED, "recovered, written off or cleared");
        final Office office = cashierOffice(row);
        requireInScope(user, office);
        postingDates.requireOpen(office, txnDate);
        final String type = String.valueOf(row.get("variance_type"));
        final boolean overage = CashVarianceConstants.TYPE_OVERAGE.equals(type);
        if (overage != CashVarianceConstants.CLEAR.equals(action)) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.variance.wrong.action",
                    overage ? "An overage can only be cleared." : "A shortage can only be recovered or written off.", varianceId);
        }
        final BigDecimal outstanding = decimal(row, "outstanding_amount");
        if (amount.compareTo(outstanding) > 0) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.variance.amount.exceeds.outstanding",
                    "The amount is more than the " + outstanding.stripTrailingZeros().toPlainString() + " still outstanding.", varianceId);
        }

        final String currencyCode = String.valueOf(row.get("currency_code"));
        final GLAccount varianceAccount = varianceAccount(type);
        final GLAccount other = glAccountId != null ? glAccounts.findOneWithNotFoundDetection(glAccountId)
                : requireAccount(FinancialActivity.CASH_AT_MAINVAULT);
        if (other.isHeaderAccount() || other.isDisabled()) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.variance.account.not.usable",
                    "The account " + other.getName() + " cannot take postings. Choose an enabled detail account.", glAccountId);
        }
        if (other.getId().equals(varianceAccount.getId())) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.variance.same.account",
                    "Choose an account other than the one that holds the " + (overage ? "overage" : "shortage") + ".", varianceId);
        }
        final String label = recover ? "Shortage recovered" : overage ? "Overage cleared" : "Shortage written off";
        final String description = StringUtils.left(label + ", count " + varianceId + (note == null ? "" : ": " + note),
                CashVarianceConstants.TEXT_MAX_LENGTH);
        final String journalId = overage ? journal(office, varianceAccount, other, currencyCode, txnDate, amount, description)
                : journal(office, other, varianceAccount, currencyCode, txnDate, amount, description);

        jdbcTemplate.update(
                "INSERT INTO m_cashier_cash_variance_resolution (variance_id, resolution_type, amount, txn_date, gl_account_id, note, "
                        + "journal_transaction_id, created_by, created_on_utc) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                varianceId, action, amount, sqlDate(txnDate), other.getId(), note, journalId, user.getId(), now());
        final BigDecimal left = outstanding.subtract(amount);
        final String status = left.signum() == 0 ? CashVarianceConstants.STATUS_CLEARED : CashVarianceConstants.STATUS_APPROVED;
        jdbcTemplate.update("UPDATE m_cashier_cash_variance SET outstanding_amount = ?, status = ?, version = version + 1 WHERE id = ?",
                left, status, varianceId);
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", status);
        changes.put("amount", amount);
        changes.put("outstandingAmount", left);
        return result(command, office, varianceId, changes);
    }

    // ---- Helpers

    /** The till balance the cashier saw, or null when it was not sent. */
    private static BigDecimal expectedAmount(JsonObject body) {
        final JsonElement value = body.get(EXPECTED_AMOUNT);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        try {
            return value.getAsBigDecimal();
        } catch (NumberFormatException | UnsupportedOperationException | IllegalStateException e) {
            final DataValidatorBuilder validator = new DataValidatorBuilder(new ArrayList<>()).resource("cash.variance.close");
            validator.reset().parameter(EXPECTED_AMOUNT).value(value.toString()).failWithCode("not.a.number");
            validator.throwValidationErrors();
            return null;
        }
    }

    private Long cashierTxn(Cashier cashier, CashierTxnType type, BigDecimal amount, String currencyCode, LocalDate txnDate, String note,
            Long varianceId) {
        final CashierTransaction txn = new CashierTransaction().setCashier(cashier).setTxnType(type.getId()).setTxnAmount(amount)
                .setTxnDate(txnDate).setTxnNote(note).setEntityType("cashvariance").setEntityId(varianceId).setCurrencyCode(currencyCode);
        cashierTxnRepository.saveAndFlush(txn);
        return txn.getId();
    }

    /** One balanced entry in the cashier's office. Returns its transaction id. */
    private String journal(Office office, GLAccount debit, GLAccount credit, String currencyCode, LocalDate date, BigDecimal amount,
            String description) {
        // Random, so it neither overflows nor repeats however large the user and office ids are; fits VARCHAR(50)
        final String transactionId = "CV-" + UUID.randomUUID().toString().replace("-", "");
        journalEntryRepository.saveAndFlush(JournalEntry.createNew(office, null, debit, currencyCode, transactionId, false, date,
                JournalEntryType.DEBIT, amount, description, null, null, null, null, null, null, null));
        journalEntryRepository.saveAndFlush(JournalEntry.createNew(office, null, credit, currencyCode, transactionId, false, date,
                JournalEntryType.CREDIT, amount, description, null, null, null, null, null, null, null));
        return transactionId;
    }

    private GLAccount varianceAccount(String type) {
        return requireAccount(CashVarianceConstants.TYPE_SHORTAGE.equals(type) ? FinancialActivity.CASHIER_SHORTAGES
                : FinancialActivity.CASHIER_OVERAGES);
    }

    private GLAccount requireAccount(FinancialActivity activity) {
        final FinancialActivityAccount account = financialActivityAccounts.findByFinancialActivityType(activity.getValue());
        if (account == null) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.variance.account.not.mapped", "No account is mapped for "
                    + activity.toString().toLowerCase(Locale.ROOT) + ". Map one under financial activity mappings first.",
                    activity.getCode());
        }
        return account.getGlAccount();
    }

    private Office cashierOffice(Map<String, Object> row) {
        final Long cashierId = number(row, "cashier_id").longValue();
        return cashierRepository.findById(cashierId).orElseThrow(() -> new CashierNotFoundException(cashierId)).getTeller().getOffice();
    }

    private Map<String, Object> lock(Long varianceId, String requiredStatus, String step) {
        final List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM m_cashier_cash_variance WHERE id = ? FOR UPDATE",
                varianceId);
        if (rows.isEmpty()) {
            throw new CashVarianceNotFoundException(varianceId);
        }
        final Map<String, Object> row = new LinkedHashMap<>();
        rows.get(0).forEach((key, value) -> row.put(key.toLowerCase(Locale.ROOT), value));
        final String status = String.valueOf(row.get("status"));
        if (!requiredStatus.equals(status)) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.variance.wrong.status",
                    "This count is " + status.toLowerCase(Locale.ROOT) + " and cannot be " + step + ".", varianceId);
        }
        return row;
    }

    private void requireInScope(AppUser user, Office office) {
        if (office == null || !Strings.CS.startsWith(office.getHierarchy(), hierarchy(user))) {
            throw new GeneralPlatformDomainRuleException("error.msg.cash.variance.office.out.of.scope",
                    "This cashier belongs to an office you do not have access to.");
        }
    }

    private static String hierarchy(AppUser user) {
        return user.getOffice() == null ? "." : user.getOffice().getHierarchy();
    }

    private static boolean canReadAll(AppUser user) {
        return !user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", CashVarianceConstants.READ_PERMISSION);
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

    private static Number number(Map<String, Object> row, String key) {
        return (Number) row.get(key);
    }

    private static BigDecimal decimal(Map<String, Object> row, String key) {
        final Object value = row.get(key);
        return value instanceof BigDecimal b ? b : new BigDecimal(String.valueOf(value));
    }

    private static CommandProcessingResult result(JsonCommand command, Office office, Long entityId, Map<String, Object> changes) {
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withOfficeId(office.getId()).withEntityId(entityId)
                .with(new LinkedHashMap<>(changes)).build();
    }

    private static Timestamp now() {
        return Timestamp.valueOf(DateUtils.getAuditLocalDateTime());
    }

    private static java.sql.Date sqlDate(LocalDate date) {
        return date == null ? null : java.sql.Date.valueOf(date);
    }

    private static final String VARIANCE_SQL = "SELECT v.id, v.cashier_id, v.teller_id, t.name AS teller_name, v.office_id, "
            + "o.name AS office_name, v.staff_id, s.display_name AS cashier_name, v.currency_code, v.txn_date, v.expected_amount, "
            + "v.counted_amount, v.variance_amount, v.outstanding_amount, v.variance_type, v.status, v.reason, v.request_json, "
            + "v.declared_by AS declared_by_id, du.username AS declared_by, v.declared_on_utc AS declared_on, xu.username AS decided_by, "
            + "v.decided_on_utc AS decided_on, v.decision_note, v.settle_txn_id, v.variance_txn_id, v.journal_transaction_id "
            + "FROM m_cashier_cash_variance v JOIN m_office o ON o.id = v.office_id LEFT JOIN m_tellers t ON t.id = v.teller_id "
            + "LEFT JOIN m_staff s ON s.id = v.staff_id LEFT JOIN m_appuser du ON du.id = v.declared_by "
            + "LEFT JOIN m_appuser xu ON xu.id = v.decided_by";
}
