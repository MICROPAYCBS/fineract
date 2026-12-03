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
package com.micropay.fineract.privacy.export;

import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import com.micropay.fineract.privacy.PrivacyConstants;
import com.micropay.fineract.privacy.consent.ClientConsentService;
import com.micropay.fineract.privacy.mask.PrivacyItem;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import com.micropay.fineract.privacy.service.PrivacyRequestInfo;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.domain.ClientIdentifierStatus;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.apache.fineract.portfolio.client.domain.Gender;
import org.apache.fineract.portfolio.client.domain.LegalForm;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.savings.SavingsAccountTransactionType;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountStatusType;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A client's own personal data for a data subject access request (EXPORT_CLIENTPERSONALDATA), unmasked.
 *
 * <p>
 * Deliberately left out, so that the export cannot tip the customer off about an investigation: FIA reports (STR, CTR
 * and others) and their transactions, AML and fraud alerts and signals, watchlist matches, blacklist entries, risk
 * scores, risk overrides and the customer risk profile, credit scoring decisions and overrides, amount holds and their
 * reasons, account block reasons and loan fraud flags. Also left out: internal accruals, the privacy access log, and
 * document files (only their details are listed).
 */
@Service
@RequiredArgsConstructor
public class ClientPersonalDataExportService {

    public static final String ENTITY = "CLIENTPERSONALDATA";
    public static final String ACTION = "EXPORT";
    public static final String PERMISSION = ACTION + "_" + ENTITY;
    /** Transactions of the last this many months (to the business date) are exported. */
    public static final int TRANSACTION_MONTHS = 12;

    private static final Pattern TABLE_NAME = Pattern.compile("^[A-Za-z0-9_]+$");

    private final PlatformSecurityContext context;
    private final JdbcTemplate jdbcTemplate;
    private final FromJsonHelper fromJsonHelper;
    private final PrivacyAccessService accessService;
    private final PrivacyAccessLogService accessLogService;
    private final ClientConsentService consentService;

    /** The export command: checks the reason and the client, and logs the export. The data is read afterwards. */
    @Transactional
    public CommandProcessingResult recordExport(Long clientId, JsonCommand command) {
        final AppUser user = context.authenticatedUser();
        final String reason = validateReason(command.json());
        accessService.requireClientInScope(user, clientId);
        accessLogService.record(user.getId(), clientId, PrivacyItem.EXPORT, "Personal data export. Reason: " + reason, false,
                PrivacyRequestInfo.ipAddress(null), PrivacyRequestInfo.correlationId());
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("reason", reason);
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(clientId).withEntityId(clientId)
                .with(changes).build();
    }

    /** Refuses a user without EXPORT_CLIENTPERSONALDATA, or a client outside the user's office tree. */
    public void requireCanExport(AppUser user, Long clientId) {
        user.validateHasPermissionTo(PERMISSION);
        accessService.requireClientInScope(user, clientId);
    }

    /** The export, built after the export command was logged. */
    @Transactional(readOnly = true)
    public Map<String, Object> export(Long clientId, AppUser user) {
        final LocalDate today = DateUtils.getBusinessLocalDate();
        final LocalDate from = today.minusMonths(TRANSACTION_MONTHS);
        final Map<String, Object> export = new LinkedHashMap<>();
        final Map<String, Object> about = new LinkedHashMap<>();
        about.put("generatedAt", ExportFormat.value(DateUtils.getAuditLocalDateTime()));
        about.put("generatedBy", user.getUsername());
        about.put("businessDate", today.toString());
        about.put("transactionsFrom", from.toString());
        about.put("transactionsTo", today.toString());
        about.put("transactionMonths", TRANSACTION_MONTHS);
        export.put("export", about);
        export.put("client", client(clientId));
        export.put("identifiers", identifiers(clientId));
        export.put("addresses", rows(ADDRESSES_SQL, clientId));
        export.put("contacts", rows(CONTACTS_SQL, clientId));
        export.put("familyMembers", rows(FAMILY_SQL, clientId));
        export.put("incomeSources", rows(INCOME_SQL, clientId));
        export.put("complianceProfile", first(rows(COMPLIANCE_SQL, clientId)));
        export.put("otherBankAccounts", rows(OTHER_BANKS_SQL, clientId));
        export.put("beneficialOwners", rows(UBO_SQL, clientId));
        export.put("datatables", datatables(clientId));
        final Map<String, Object> consents = consentService.consentData(clientId);
        consents.remove("clientId");
        export.put("consents", consents);
        export.put("savingsAccounts", savingsAccounts(clientId, from, today));
        export.put("loans", loans(clientId, from, today));
        export.put("shareAccounts", rows(SHARES_SQL, clientId));
        export.put("notes", rows(NOTES_SQL, clientId));
        export.put("documents", rows(DOCUMENTS_SQL, clientId, clientId));
        return export;
    }

    private Map<String, Object> client(Long clientId) {
        final Map<String, Object> client = first(rows(CLIENT_SQL, clientId));
        if (client == null) {
            return null;
        }
        client.put("status", label(client.remove("statusEnum"), v -> ClientStatus.fromInt(v).name()));
        client.put("legalForm", label(client.remove("legalFormEnum"), v -> {
            final LegalForm form = LegalForm.fromInt(v);
            return form == null ? null : form.name();
        }));
        client.put("gender", label(client.remove("genderEnum"), v -> Gender.fromInt(v).name()));
        client.put("nonPerson", first(rows(NON_PERSON_SQL, clientId)));
        return client;
    }

    private List<Map<String, Object>> identifiers(Long clientId) {
        final List<Map<String, Object>> rows = rows(IDENTIFIERS_SQL, clientId);
        rows.forEach(r -> r.put("status", label(r.remove("status"), v -> ClientIdentifierStatus.fromInt(v).name())));
        return rows;
    }

    private List<Map<String, Object>> savingsAccounts(Long clientId, LocalDate from, LocalDate to) {
        final List<Map<String, Object>> accounts = rows(SAVINGS_SQL, clientId);
        for (Map<String, Object> account : accounts) {
            account.put("status", label(account.remove("statusEnum"), v -> SavingsAccountStatusType.fromInt(v).name()));
            account.put("accountType", label(account.remove("depositTypeEnum"), v -> switch (v) {
                case 200 -> "Fixed deposit";
                case 300 -> "Recurring deposit";
                default -> "Savings";
            }));
            final Long id = ((Number) account.remove("id")).longValue();
            final List<Map<String, Object>> transactions = rows(SAVINGS_TRANSACTIONS_SQL, id, java.sql.Date.valueOf(from),
                    java.sql.Date.valueOf(to));
            transactions.removeIf(
                    t -> t.get("typeEnum") instanceof Number n && ExportFormat.EXCLUDED_SAVINGS_TRANSACTION_TYPES.contains(n.intValue()));
            transactions.forEach(t -> t.put("type", label(t.remove("typeEnum"), v -> SavingsAccountTransactionType.fromInt(v).name())));
            account.put("transactions", transactions);
        }
        return accounts;
    }

    private List<Map<String, Object>> loans(Long clientId, LocalDate from, LocalDate to) {
        final List<Map<String, Object>> loans = rows(LOANS_SQL, clientId);
        for (Map<String, Object> loan : loans) {
            loan.put("status", label(loan.remove("loanStatusId"), v -> LoanStatus.fromInt(v).name()));
            final Long id = ((Number) loan.remove("id")).longValue();
            final List<Map<String, Object>> transactions = rows(LOAN_TRANSACTIONS_SQL, id, java.sql.Date.valueOf(from),
                    java.sql.Date.valueOf(to));
            transactions.removeIf(
                    t -> t.get("typeEnum") instanceof Number n && ExportFormat.EXCLUDED_LOAN_TRANSACTION_TYPES.contains(n.intValue()));
            transactions.forEach(t -> {
                final Object type = t.remove("typeEnum");
                t.put("type", type instanceof Number n ? ExportFormat.loanTransactionType(n.intValue()) : null);
            });
            loan.put("transactions", transactions);
        }
        return loans;
    }

    /** Every data table registered against clients: its rows for this client, without the client id column. */
    private List<Map<String, Object>> datatables(Long clientId) {
        final List<String> tables = jdbcTemplate.queryForList(
                "SELECT registered_table_name FROM x_registered_table WHERE application_table_name = 'm_client' ORDER BY registered_table_name",
                String.class);
        final List<Map<String, Object>> result = new ArrayList<>();
        for (String table : tables) {
            if (!TABLE_NAME.matcher(table).matches()) {
                continue;
            }
            final List<Map<String, Object>> rows = new ArrayList<>();
            for (Map<String, Object> raw : jdbcTemplate.queryForList("SELECT * FROM " + table + " WHERE client_id = ?", clientId)) {
                final Map<String, Object> row = new LinkedHashMap<>();
                raw.forEach((column, value) -> {
                    if (!"client_id".equalsIgnoreCase(column)) {
                        row.put(column, ExportFormat.value(value));
                    }
                });
                rows.add(row);
            }
            if (!rows.isEmpty()) {
                final Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("name", table);
                entry.put("rows", rows);
                result.add(entry);
            }
        }
        return result;
    }

    private List<Map<String, Object>> rows(String sql, Object... args) {
        final List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> raw : jdbcTemplate.queryForList(sql, args)) {
            rows.add(ExportFormat.row(raw));
        }
        return rows;
    }

    private static Map<String, Object> first(List<Map<String, Object>> rows) {
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static String label(Object value, Function<Integer, String> name) {
        if (!(value instanceof Number number)) {
            return null;
        }
        try {
            return ExportFormat.humanize(name.apply(number.intValue()));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String validateReason(String json) {
        final String body = StringUtils.isBlank(json) ? "{}" : json;
        fromJsonHelper.checkForUnsupportedParameters(new TypeToken<Map<String, Object>>() {}.getType(), body,
                Set.of(PrivacyConstants.REASON_PARAM));
        final JsonElement element = fromJsonHelper.parse(body);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource("privacy.export");
        final String reason = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(PrivacyConstants.REASON_PARAM, element));
        validator.reset().parameter(PrivacyConstants.REASON_PARAM).value(reason).notBlank()
                .notExceedingLengthOf(PrivacyConstants.REASON_MAX_LENGTH);
        validator.throwValidationErrors();
        return reason;
    }

    // Left out of the client on purpose: customer_risk_profile_cv_id (risk rating) and sub_status (can carry blocks).
    private static final String CLIENT_SQL = "SELECT c.id, c.account_no, c.external_id, c.status_enum, c.legal_form_enum, "
            + "t.title_name AS title, c.firstname AS first_name, c.middlename AS middle_name, c.lastname AS last_name, "
            + "c.fullname AS full_name, c.display_name, c.date_of_birth, c.gender_enum, ms.code_value AS marital_status, "
            + "nat.code_value AS nationality, c.mobile_no AS mobile_number, c.alternative_mobile_no AS alternative_mobile_number, "
            + "c.email_address, c.alternative_email_address, c.tax_identification_number, ct.code_value AS client_type, "
            + "cl.code_value AS classification, cc.class_name AS customer_class, si.sub_industry_name AS industry, o.name AS office, "
            + "s.display_name AS relationship_officer, c.submittedon_date AS submitted_on_date, c.activation_date AS activated_on_date, "
            + "c.closedon_date AS closed_on_date FROM m_client c JOIN m_office o ON o.id = c.office_id "
            + "LEFT JOIN m_client_title t ON t.id = c.title_id LEFT JOIN m_code_value ms ON ms.id = c.marital_status_cv_id "
            + "LEFT JOIN m_code_value nat ON nat.id = c.nationality_country_id LEFT JOIN m_code_value ct ON ct.id = c.client_type_cv_id "
            + "LEFT JOIN m_code_value cl ON cl.id = c.client_classification_cv_id LEFT JOIN m_customer_class cc ON cc.id = c.customer_class_id "
            + "LEFT JOIN m_sub_industry si ON si.id = c.sub_industry_id LEFT JOIN m_staff s ON s.id = c.staff_id WHERE c.id = ?";
    private static final String NON_PERSON_SQL = "SELECT con.code_value AS constitution, np.incorp_no AS incorporation_number, "
            + "np.incorp_validity_till AS incorporation_valid_until, bl.code_value AS main_business_line, np.remarks "
            + "FROM m_client_non_person np LEFT JOIN m_code_value con ON con.id = np.constitution_cv_id "
            + "LEFT JOIN m_code_value bl ON bl.id = np.main_business_line_cv_id WHERE np.client_id = ?";
    private static final String IDENTIFIERS_SQL = "SELECT dt.code_value AS document_type, ci.document_key AS document_number, ci.status, "
            + "ci.description, ci.issuance_date, ci.expiry_date FROM m_client_identifier ci "
            + "LEFT JOIN m_code_value dt ON dt.id = ci.document_type_id WHERE ci.client_id = ? ORDER BY ci.id";
    private static final String ADDRESSES_SQL = "SELECT at.code_value AS address_type, ca.is_primary AS primary_address, "
            + "ca.is_active AS active, a.street, a.address_line_1, a.address_line_2, a.address_line_3, a.town_village, a.city, "
            + "a.county_district, sp.code_value AS state_province, co.code_value AS country, a.postal_code "
            + "FROM m_client_address ca JOIN m_address a ON a.id = ca.address_id LEFT JOIN m_code_value at ON at.id = ca.address_type_id "
            + "LEFT JOIN m_code_value sp ON sp.id = a.state_province_id LEFT JOIN m_code_value co ON co.id = a.country_id "
            + "WHERE ca.client_id = ? ORDER BY ca.id";
    private static final String CONTACTS_SQL = "SELECT t.type_name AS contact_type, cc.contact_value AS value, "
            + "CASE WHEN cc.is_primary = 'Y' THEN TRUE ELSE FALSE END AS primary_contact FROM m_client_contact cc "
            + "LEFT JOIN m_contact_type t ON t.id = cc.contact_type_id WHERE cc.client_id = ? ORDER BY cc.id";
    private static final String FAMILY_SQL = "SELECT f.firstname AS first_name, f.middlename AS middle_name, f.lastname AS last_name, "
            + "r.code_value AS relationship, g.code_value AS gender, ms.code_value AS marital_status, f.date_of_birth, f.age, "
            + "p.code_value AS profession, f.qualification, f.mobile_number, f.email_address, f.address, f.is_dependent AS dependent "
            + "FROM m_family_members f LEFT JOIN m_code_value r ON r.id = f.relationship_cv_id "
            + "LEFT JOIN m_code_value g ON g.id = f.gender_cv_id LEFT JOIN m_code_value ms ON ms.id = f.marital_status_cv_id "
            + "LEFT JOIN m_code_value p ON p.id = f.profession_cv_id WHERE f.client_id = ? ORDER BY f.id";
    private static final String INCOME_SQL = "SELECT st.code_value AS income_source_type, sf.code_value AS source_of_funds, "
            + "i.employer_business_name, i.employer_address, i.occupation, si.sub_industry_name AS industry, i.monthly_income, "
            + "i.income_currency_code AS currency, fr.code_value AS frequency, i.start_date, i.end_date, "
            + "CASE WHEN i.is_primary_source = 'Y' THEN TRUE ELSE FALSE END AS primary_source, i.remarks, i.status "
            + "FROM m_client_income_source i LEFT JOIN m_code_value st ON st.id = i.income_source_type_id "
            + "LEFT JOIN m_code_value sf ON sf.id = i.source_of_funds_id LEFT JOIN m_code_value fr ON fr.id = i.income_frequency_id "
            + "LEFT JOIN m_sub_industry si ON si.id = i.sub_industry_id WHERE i.client_id = ? ORDER BY i.id";
    private static final String COMPLIANCE_SQL = "SELECT CASE p.has_other_bank_accounts WHEN 'Y' THEN TRUE WHEN 'N' THEN FALSE END "
            + "AS has_other_bank_accounts, CASE p.is_pep WHEN 'Y' THEN TRUE WHEN 'N' THEN FALSE END AS politically_exposed, "
            + "p.pep_position AS political_position, p.pep_relative_name AS politically_exposed_relative, "
            + "CASE p.us_citizen_or_resident WHEN 'Y' THEN TRUE WHEN 'N' THEN FALSE END AS us_citizen_or_resident, "
            + "CASE p.fatca_registered WHEN 'Y' THEN TRUE WHEN 'N' THEN FALSE END AS fatca_registered, "
            + "p.fatca_registration_no AS fatca_registration_number, p.dpf_alternative_bank_name AS alternative_bank_name, "
            + "p.dpf_alternative_account_number AS alternative_bank_account_number FROM m_client_compliance_profile p WHERE p.client_id = ?";
    private static final String OTHER_BANKS_SQL = "SELECT bank_name, branch_name, account_number FROM m_client_other_bank_account "
            + "WHERE client_id = ? ORDER BY display_order, id";
    private static final String UBO_SQL = "SELECT u.ubo_name AS name, u.ownership_percentage, it.code_value AS identification_type, "
            + "u.identification_number, nat.code_value AS nationality, u.status FROM m_client_ubo u "
            + "LEFT JOIN m_code_value it ON it.id = u.identification_type_id LEFT JOIN m_code_value nat ON nat.id = u.nationality_country_id "
            + "WHERE u.client_id = ? ORDER BY u.id";
    // Left out: reason_for_block, sub_status_enum (blocks), on-hold amounts and their reasons.
    private static final String SAVINGS_SQL = "SELECT sa.id, sa.account_no, sa.external_id, p.name AS product, sa.deposit_type_enum, "
            + "sa.status_enum, sa.currency_code AS currency, sa.nominal_annual_interest_rate AS annual_interest_rate, "
            + "sa.submittedon_date AS submitted_on_date, sa.activatedon_date AS activated_on_date, sa.closedon_date AS closed_on_date, "
            + "sa.account_balance_derived AS balance, sa.total_deposits_derived AS total_deposits, "
            + "sa.total_withdrawals_derived AS total_withdrawals, sa.total_interest_posted_derived AS total_interest_posted "
            + "FROM m_savings_account sa JOIN m_savings_product p ON p.id = sa.product_id WHERE sa.client_id = ? ORDER BY sa.id";
    private static final String SAVINGS_TRANSACTIONS_SQL = "SELECT t.transaction_date AS date, t.transaction_type_enum AS type_enum, "
            + "t.amount, t.running_balance_derived AS balance_after, t.is_reversed AS reversed, pt.value AS payment_type, "
            + "pd.receipt_number, t.ref_no AS reference FROM m_savings_account_transaction t "
            + "LEFT JOIN m_payment_detail pd ON pd.id = t.payment_detail_id LEFT JOIN m_payment_type pt ON pt.id = pd.payment_type_id "
            + "WHERE t.savings_account_id = ? AND t.transaction_date >= ? AND t.transaction_date <= ? ORDER BY t.transaction_date, t.id";
    // Left out: is_fraud, NPA reasons, write-off and charge-off reasons.
    private static final String LOANS_SQL = "SELECT l.id, l.account_no, l.external_id, p.name AS product, l.loan_status_id, "
            + "l.currency_code AS currency, l.principal_amount, l.annual_nominal_interest_rate AS annual_interest_rate, "
            + "l.number_of_repayments, l.submittedon_date AS submitted_on_date, l.disbursedon_date AS disbursed_on_date, "
            + "l.expected_maturedon_date AS expected_maturity_date, l.closedon_date AS closed_on_date, "
            + "l.principal_outstanding_derived AS principal_outstanding, l.total_outstanding_derived AS total_outstanding, "
            + "l.total_repayment_derived AS total_repaid FROM m_loan l JOIN m_product_loan p ON p.id = l.product_id "
            + "WHERE l.client_id = ? ORDER BY l.id";
    private static final String LOAN_TRANSACTIONS_SQL = "SELECT t.transaction_date AS date, t.transaction_type_enum AS type_enum, "
            + "t.amount, t.principal_portion_derived AS principal, t.interest_portion_derived AS interest, "
            + "t.fee_charges_portion_derived AS fees, t.penalty_charges_portion_derived AS penalties, "
            + "t.outstanding_loan_balance_derived AS balance_after, t.is_reversed AS reversed, pt.value AS payment_type, "
            + "pd.receipt_number FROM m_loan_transaction t LEFT JOIN m_payment_detail pd ON pd.id = t.payment_detail_id "
            + "LEFT JOIN m_payment_type pt ON pt.id = pd.payment_type_id "
            + "WHERE t.loan_id = ? AND t.transaction_date >= ? AND t.transaction_date <= ? ORDER BY t.transaction_date, t.id";
    private static final String SHARES_SQL = "SELECT s.account_no, p.name AS product, s.total_approved_shares AS shares, "
            + "s.currency_code AS currency, s.submitted_date AS submitted_on_date, s.activated_date AS activated_on_date, "
            + "s.closed_date AS closed_on_date FROM m_share_account s JOIN m_share_product p ON p.id = s.product_id "
            + "WHERE s.client_id = ? ORDER BY s.id";
    private static final String NOTES_SQL = "SELECT n.note, n.created_on_utc AS created_at FROM m_note n WHERE n.client_id = ? "
            + "AND n.loan_id IS NULL AND n.savings_account_id IS NULL AND n.share_account_id IS NULL ORDER BY n.id";
    private static final String DOCUMENTS_SQL = "SELECT d.name, d.file_name, d.type AS content_type, d.size, d.description, "
            + "d.issuance_date, d.expiry_date, CASE WHEN d.parent_entity_type = 'clients' THEN 'Customer' ELSE 'Identification' END "
            + "AS attached_to FROM m_document d WHERE (d.parent_entity_type = 'clients' AND d.parent_entity_id = ?) "
            + "OR (d.parent_entity_type = 'client_identifiers' AND d.parent_entity_id IN "
            + "(SELECT ci.id FROM m_client_identifier ci WHERE ci.client_id = ?)) ORDER BY d.id";
}
