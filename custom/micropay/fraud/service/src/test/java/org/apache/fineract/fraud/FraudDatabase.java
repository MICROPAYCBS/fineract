/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud;

import com.google.gson.JsonParser;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * An in-memory database with the tables the fraud module uses, in PostgreSQL mode, so that a test runs the module's own
 * SQL. Each instance is a database of its own, with a head office, a branch and two users.
 */
public final class FraudDatabase {

    public static final LocalDate TODAY = LocalDate.of(2026, 12, 2);
    public static final Long HEAD_OFFICE = 1L;
    public static final Long BRANCH = 2L;
    public static final Long MAKER = 1L;
    public static final Long CHECKER = 2L;

    private final JdbcTemplate jdbc;
    private final AtomicLong ids = new AtomicLong(100);

    public FraudDatabase() {
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID()
                        + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1",
                "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("fraud-schema.sql")).execute(source);
        jdbc = new JdbcTemplate(source);
        row("m_office", Map.of("id", HEAD_OFFICE, "name", "Head Office"));
        row("m_office", Map.of("id", BRANCH, "name", "Gulu", "parent_id", HEAD_OFFICE));
        row("m_appuser", Map.of("id", MAKER, "username", "maker", "firstname", "Mary", "lastname", "Maker", "email", "mary@test.example"));
        row("m_appuser", Map.of("id", CHECKER, "username", "checker", "firstname", "Carl", "lastname", "Checker"));
    }

    /** The tenant and the business date services read from the thread. */
    public static void signIn() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
    }

    public static JsonCommand command(String json) {
        return JsonCommand.fromJsonElement(null, JsonParser.parseString(json), new FromJsonHelper());
    }

    public JdbcTemplate jdbc() {
        return jdbc;
    }

    /** Adds a row; the id is made up unless given. */
    public Long row(String table, Map<String, Object> values) {
        final Map<String, Object> all = new HashMap<>(values);
        if (!"m_holiday_office".equals(table) && !"m_client_risk_score".equals(table)) {
            all.putIfAbsent("id", ids.incrementAndGet());
        }
        final List<String> columns = List.copyOf(all.keySet());
        jdbc.update("INSERT INTO " + table + " (" + String.join(", ", columns) + ") VALUES ("
                + String.join(", ", columns.stream().map(c -> "?").toList()) + ")", columns.stream().map(all::get).toArray());
        return all.get("id") instanceof Number n ? n.longValue() : null;
    }

    public Long client(String name) {
        final long id = ids.incrementAndGet();
        return row("m_client", Map.of("id", id, "account_no", "AB" + id, "display_name", name, "office_id", BRANCH, "status_enum", 300,
                "legal_form_enum", 1, "activation_date", LocalDate.of(2020, 1, 1)));
    }

    public Long savings(Long clientId, String currency) {
        final long id = ids.incrementAndGet();
        return row("m_savings_account", Map.of("id", id, "account_no", "S" + id, "client_id", clientId, "currency_code", currency,
                "status_enum", 300, "sub_status_enum", 0));
    }

    /** A deposit (1) or withdrawal (2), paid in the way given. */
    public Long savingsTransaction(Long savingsId, int type, LocalDate date, String amount, Long paymentTypeId) {
        return row("m_savings_account_transaction",
                Map.of("savings_account_id", savingsId, "transaction_type_enum", type, "transaction_date", date, "amount",
                        new java.math.BigDecimal(amount), "is_reversed", false, "payment_detail_id",
                        row("m_payment_detail", Map.of("payment_type_id", paymentTypeId, "receipt_number", "R-1"))));
    }

    public Long paymentType(String name, boolean cash) {
        return row("m_payment_type", Map.of("value", name, "is_cash_payment", cash));
    }

    /** A value of a code, which is made when it does not exist yet. */
    public Long codeValue(String code, String value) {
        final List<Long> codes = jdbc.queryForList("SELECT id FROM m_code WHERE code_name = ?", Long.class, code);
        final Long codeId = codes.isEmpty() ? row("m_code", Map.of("code_name", code)) : codes.get(0);
        return row("m_code_value", Map.of("code_id", codeId, "code_value", value));
    }

    public void set(String table, Long id, String column, Object value) {
        jdbc.update("UPDATE " + table + " SET " + column + " = ? WHERE id = ?", value, id);
    }
}
