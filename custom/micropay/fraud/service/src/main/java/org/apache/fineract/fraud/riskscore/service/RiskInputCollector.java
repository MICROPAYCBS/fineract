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
package org.apache.fineract.fraud.riskscore.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.riskscore.data.RiskInputs;
import org.apache.fineract.fraud.riskscore.data.RiskLevel;
import org.apache.fineract.fraud.riskscore.data.RiskScoreSettings;
import org.apache.fineract.fraud.riskscore.data.RiskSignals;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Reads what a customer's score is calculated from: compliance profile, beneficial owners, countries, industry,
 * customer class, deposits, blacklist and the fraud engine's last report.
 */
@Component
@RequiredArgsConstructor
public class RiskInputCollector {

    private static final int LEGAL_FORM_ENTITY = 2;
    private static final int DEPOSIT = 1;

    private final JdbcTemplate jdbcTemplate;
    private final RiskScoreRepository repository;

    public RiskInputs collect(Long clientId, RiskScoreSettings settings, LocalDate today) {
        final Map<String, Object> client = jdbcTemplate.queryForMap("SELECT legal_form_enum, activation_date, nationality_country_id, "
                + "sub_industry_id, customer_class_id FROM m_client WHERE id = ?", clientId);

        final List<Map<String, Object>> compliance = jdbcTemplate
                .queryForList("SELECT is_pep, pep_position FROM m_client_compliance_profile WHERE client_id = ?", clientId);
        final boolean pep = !compliance.isEmpty() && yes(compliance.get(0).get("is_pep"));
        final String pepPosition = pep ? blankToNull(compliance.get(0).get("pep_position")) : null;
        final Long pepOwners = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM m_client_ubo WHERE client_id = ? AND status = 'ACTIVE' "
                + "AND pep_flag IN ('Y', 'y', '1', 'T', 't')", Long.class, clientId);

        // the riskiest of nationality and active address countries
        RiskLevel countryLevel = RiskLevel.NONE;
        String countryName = null;
        final List<Map<String, Object>> countries = jdbcTemplate.queryForList(
                "SELECT v.code_value, r.risk_level FROM m_code_value v "
                        + "LEFT JOIN m_country_risk r ON r.country_cv_id = v.id WHERE v.id = ? UNION ALL "
                        + "SELECT v.code_value, r.risk_level FROM m_client_address ca JOIN m_address a ON a.id = ca.address_id "
                        + "JOIN m_code_value v ON v.id = a.country_id LEFT JOIN m_country_risk r ON r.country_cv_id = v.id "
                        + "WHERE ca.client_id = ? AND ca.is_active = ?",
                number(client.get("nationality_country_id")), clientId, Boolean.TRUE);
        for (Map<String, Object> country : countries) {
            final RiskLevel level = RiskLevel.parse((String) country.get("risk_level"));
            if (level.ordinal() > countryLevel.ordinal()) {
                countryLevel = level;
                countryName = (String) country.get("code_value");
            }
        }

        RiskLevel industryLevel = RiskLevel.NONE;
        String industryName = null;
        boolean industryEdd = false;
        BigDecimal expectedTurnover = null;
        final Long subIndustryId = number(client.get("sub_industry_id"));
        if (subIndustryId != null) {
            final List<Map<String, Object>> industry = jdbcTemplate.queryForList("SELECT s.sub_industry_name, s.aml_risk_level AS s_aml, "
                    + "s.risk_level AS s_risk, s.requires_edd AS s_edd, s.prohibited_flag AS s_prohibited, s.expected_turnover_max AS s_turnover, "
                    + "i.industry_name, i.aml_risk_level AS i_aml, i.risk_level AS i_risk, i.requires_edd AS i_edd, "
                    + "i.prohibited_industry_flag AS i_prohibited, i.expected_turnover_max AS i_turnover "
                    + "FROM m_sub_industry s LEFT JOIN m_industry i ON i.id = s.industry_id WHERE s.id = ?", subIndustryId);
            if (!industry.isEmpty()) {
                final Map<String, Object> row = industry.get(0);
                industryLevel = RiskLevel.max(level(row.get("s_aml"), row.get("s_risk"), row.get("s_prohibited")),
                        level(row.get("i_aml"), row.get("i_risk"), row.get("i_prohibited")));
                industryName = (String) row.get("sub_industry_name");
                industryEdd = yes(row.get("s_edd")) || yes(row.get("i_edd"));
                expectedTurnover = row.get("s_turnover") != null ? (BigDecimal) row.get("s_turnover") : (BigDecimal) row.get("i_turnover");
            }
        }

        RiskLevel classLevel = RiskLevel.NONE;
        String className = null;
        final Long classId = number(client.get("customer_class_id"));
        if (classId != null) {
            final List<Map<String, Object>> customerClass = jdbcTemplate
                    .queryForList("SELECT class_name, risk_level FROM m_customer_class WHERE id = ?", classId);
            if (!customerClass.isEmpty()) {
                classLevel = RiskLevel.parse((String) customerClass.get(0).get("risk_level"));
                className = (String) customerClass.get(0).get("class_name");
            }
        }

        final Map<String, Object> credits = jdbcTemplate.queryForMap("SELECT SUM(t.amount) AS total, "
                + "SUM(CASE WHEN pt.is_cash_payment = ? THEN t.amount ELSE 0 END) AS cash FROM m_savings_account_transaction t "
                + "JOIN m_savings_account s ON s.id = t.savings_account_id LEFT JOIN m_payment_detail pd ON pd.id = t.payment_detail_id "
                + "LEFT JOIN m_payment_type pt ON pt.id = pd.payment_type_id WHERE s.client_id = ? AND t.transaction_type_enum = ? "
                + "AND t.is_reversed = ? AND t.transaction_date > ?", Boolean.TRUE, clientId, DEPOSIT, Boolean.FALSE,
                Date.valueOf(today.minusDays(settings.lookbackDays())));

        final Long blacklisted = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_client_blacklist WHERE client_id = ? "
                        + "AND status IN ('ACTIVE', 'PENDING_REVIEW') AND start_date <= ? AND (end_date IS NULL OR end_date >= ?)",
                Long.class, clientId, Date.valueOf(today), Date.valueOf(today));
        final RiskSignals signals = repository.findSignals(clientId);
        final Object activation = client.get("activation_date");
        final LocalDate activationDate = activation instanceof Date d ? d.toLocalDate() : activation instanceof LocalDate l ? l : null;

        return new RiskInputs(pep, pepPosition, pepOwners == null ? 0 : pepOwners.intValue(), countryLevel, countryName, industryLevel,
                industryName, industryEdd,
                number(client.get("legal_form_enum")) != null && number(client.get("legal_form_enum")) == LEGAL_FORM_ENTITY, classLevel,
                className, decimal(credits.get("cash")), decimal(credits.get("total")), expectedTurnover, signals.openAlerts(),
                signals.confirmedAlerts(), signals.openWatchlistMatches(), blacklisted == null ? 0 : blacklisted.intValue(), activationDate,
                today);
    }

    private static RiskLevel level(Object aml, Object risk, Object prohibited) {
        if (yes(prohibited)) {
            return RiskLevel.HIGH;
        }
        final RiskLevel amlLevel = RiskLevel.parse((String) aml);
        return amlLevel != RiskLevel.NONE ? amlLevel : RiskLevel.parse((String) risk);
    }

    static boolean yes(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value == null) {
            return false;
        }
        final String s = value.toString().trim();
        return s.equalsIgnoreCase("Y") || s.equalsIgnoreCase("YES") || s.equals("1") || s.equalsIgnoreCase("T")
                || s.equalsIgnoreCase("TRUE");
    }

    private static String blankToNull(Object value) {
        return value == null || value.toString().isBlank() ? null : value.toString().trim();
    }

    private static Long number(Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }

    private static BigDecimal decimal(Object value) {
        return value instanceof BigDecimal b ? b : value instanceof Number n ? BigDecimal.valueOf(n.doubleValue()) : null;
    }
}
