/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.input;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.scoring.ScoringDatabase;
import org.apache.fineract.scoring.exception.ScoringConfigurationException;
import org.apache.fineract.scoring.input.ScoringInputCollector.LoanFacts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.JdbcTemplate;

class ScoringInputCollectorTest {

    private final ScoringDatabase database = new ScoringDatabase();
    private final JdbcTemplate jdbc = this.database.jdbc;
    private ScoringInputCollector collector;

    @BeforeEach
    void setUp() {
        final DatabaseTypeResolver type = mock(DatabaseTypeResolver.class);
        lenient().when(type.isPostgreSQL()).thenReturn(true);
        this.collector = new ScoringInputCollector(this.jdbc, new DatabaseSpecificSQLGenerator(type, null));
        this.database.client(20, 2);
    }

    @AfterEach
    void tearDown() {
        ScoringDatabase.close();
    }

    @Test
    void aClientWithNothingOnRecordHasMissingValuesOrZero() {
        final Map<String, Object> inputs = forClient();
        assertThat(inputs).containsEntry("CLIENT_AGE_YEARS", null).containsEntry("CLIENT_MONTHS_ACTIVE", null)
                .containsEntry("CLIENT_LEGAL_FORM", null).containsEntry("CLIENT_IS_STAFF", null)
                .containsEntry("CLIENT_MONTHLY_INCOME", null).containsEntry("CLIENT_MAX_DAYS_LATE_HISTORY", null)
                .containsEntry("LOAN_PRINCIPAL", null).containsEntry("LOAN_NUMBER_OF_REPAYMENTS", null)
                .containsEntry("LOAN_PRINCIPAL_TO_MONTHLY_INCOME", null).containsEntry("CLIENT_HAS_EXPIRED_ID", false)
                .containsEntry("CLIENT_BLACKLISTED_FOR_LOANS", false).containsEntry("CLIENT_CLASS_NOT_LOAN_ELIGIBLE", false);
        for (String code : new String[] { "CLIENT_ACTIVE_LOANS", "CLIENT_CLOSED_LOANS", "CLIENT_OUTSTANDING_PRINCIPAL",
                "CLIENT_CURRENT_DAYS_IN_ARREARS", "SAVINGS_BALANCE", "SAVINGS_MONTHLY_DEPOSITS_6M", "SAVINGS_TRANSACTIONS_6M" }) {
            number(code, "0", inputs);
        }
        assertThat(inputs.keySet()).as("every built-in input is there")
                .containsExactlyInAnyOrderElementsOf(ScoringCharacteristics.BUILT_IN.stream().map(c -> c.code()).toList());
    }

    @Test
    void theClientsOwnDetails() {
        this.jdbc.update("UPDATE m_client SET date_of_birth = '1990-12-16', activation_date = '2025-10-15', legal_form_enum = 1,"
                + " is_staff = TRUE, customer_class_id = 2 WHERE id = 20");
        this.jdbc.update("INSERT INTO m_client_income_source VALUES (20, 200, NULL, NULL, 'ACTIVE'), (20, 300, '2026-12-15', '2026-12-15',"
                + " 'ACTIVE'), (20, 50, NULL, '2026-12-14', 'ACTIVE'), (20, 60, '2026-12-16', NULL, 'ACTIVE'), (20, 70, NULL, NULL, 'INACTIVE')");
        this.jdbc.update("INSERT INTO m_client_identifier VALUES (20, 200, '2026-12-15'), (20, 100, '2020-01-01'), (20, 200, NULL)");
        final Map<String, Object> inputs = forClient();
        number("CLIENT_AGE_YEARS", "35", inputs);
        number("CLIENT_MONTHS_ACTIVE", "14", inputs);
        assertEquals("PERSON", inputs.get("CLIENT_LEGAL_FORM"));
        assertEquals(true, inputs.get("CLIENT_IS_STAFF"));
        number("CLIENT_MONTHLY_INCOME", "500", inputs);
        assertEquals(false, inputs.get("CLIENT_HAS_EXPIRED_ID"), "valid until today, and an inactive one does not count");
        assertEquals(true, inputs.get("CLIENT_CLASS_NOT_LOAN_ELIGIBLE"));

        this.jdbc.update("INSERT INTO m_client_identifier VALUES (20, 200, '2026-12-14')");
        this.jdbc.update("UPDATE m_client SET legal_form_enum = 2, customer_class_id = 1");
        final Map<String, Object> later = forClient();
        assertEquals(true, later.get("CLIENT_HAS_EXPIRED_ID"));
        assertEquals("ENTITY", later.get("CLIENT_LEGAL_FORM"));
        assertEquals(false, later.get("CLIENT_CLASS_NOT_LOAN_ELIGIBLE"));
    }

    @Test
    void onlyABlacklistingThatBlocksLoansTodayCounts() {
        this.jdbc.update("INSERT INTO m_client_blacklist VALUES (20, 'ACTIVE', 'N', '2020-01-01', NULL), (20, 'REMOVED', 'Y', '2020-01-01',"
                + " NULL), (20, 'ACTIVE', 'Y', '2026-12-16', NULL), (20, 'ACTIVE', 'Y', '2020-01-01', '2026-12-14')");
        assertEquals(false, forClient().get("CLIENT_BLACKLISTED_FOR_LOANS"));
        this.jdbc.update("INSERT INTO m_client_blacklist VALUES (20, 'PENDING_REVIEW', 'Y', '2026-12-15', '2026-12-15')");
        assertEquals(true, forClient().get("CLIENT_BLACKLISTED_FOR_LOANS"));
    }

    @Test
    void loanHistoryLeavesOutTheLoanBeingScored() {
        this.database.loan(1, 20L, 300);
        this.database.loan(2, 20L, 300);
        this.database.loan(3, 20L, 600);
        this.jdbc.update("INSERT INTO m_loan_arrears_aging VALUES (1, '2026-12-05'), (2, '2026-12-01'), (3, '2020-01-01')");
        this.jdbc.update("INSERT INTO m_loan_repayment_schedule VALUES (3, '2025-01-01', '2025-01-08'), (3, '2025-02-01', '2025-02-01'),"
                + " (1, '2026-12-05', NULL)");
        final Map<String, Object> inputs = this.collector.collect(new LoanFacts(1L, 20L, 5L, new BigDecimal("1000"), 4), Set.of());
        number("CLIENT_ACTIVE_LOANS", "1", inputs);
        number("CLIENT_CLOSED_LOANS", "1", inputs);
        number("CLIENT_OUTSTANDING_PRINCIPAL", "600", inputs);
        number("CLIENT_CURRENT_DAYS_IN_ARREARS", "14", inputs);
        number("CLIENT_MAX_DAYS_LATE_HISTORY", "7", inputs);
        number("LOAN_PRINCIPAL", "1000", inputs);
        number("LOAN_NUMBER_OF_REPAYMENTS", "4", inputs);
        number("CLIENT_ACTIVE_LOANS", "2", forClient());

        this.jdbc.update("INSERT INTO m_client_income_source VALUES (20, 300, NULL, NULL, 'ACTIVE')");
        number("LOAN_PRINCIPAL_TO_MONTHLY_INCOME", "3.3333",
                this.collector.collect(new LoanFacts(1L, 20L, 5L, new BigDecimal("1000"), 4), Set.of()));
    }

    @Test
    void onTimePayersHaveZeroDaysLate() {
        this.database.loan(3, 20L, 600);
        this.jdbc.update("INSERT INTO m_loan_repayment_schedule VALUES (3, '2025-02-01', '2025-01-20')");
        number("CLIENT_MAX_DAYS_LATE_HISTORY", "0", forClient());
    }

    @Test
    void savingsOfTheLast180Days() {
        final LocalDate first = ScoringDatabase.TODAY.minusDays(180);
        this.jdbc.update("INSERT INTO m_savings_account VALUES (1, 20, 300, 700), (2, 20, 300, 50), (3, 20, 600, 9)");
        this.jdbc.update(
                "INSERT INTO m_savings_account_transaction VALUES (1, 1, FALSE, ?, 100), (2, 1, FALSE, '2026-12-01', 25),"
                        + " (1, 2, FALSE, '2026-12-01', 40), (1, 1, TRUE, '2026-12-01', 1000), (1, 1, FALSE, ?, 1000)",
                first, first.minusDays(1));
        final Map<String, Object> inputs = forClient();
        number("SAVINGS_BALANCE", "750", inputs);
        number("SAVINGS_MONTHLY_DEPOSITS_6M", "20.83", inputs);
        number("SAVINGS_TRANSACTIONS_6M", "3", inputs);
    }

    @Test
    void theLoanAsStored() {
        this.database.loan(1, 20L, 100);
        this.jdbc.update("UPDATE m_loan SET principal_amount = 0, principal_amount_proposed = 800");
        final LoanFacts facts = this.collector.loanFacts(1L);
        assertThat(facts.principal()).as("the proposed amount, before there is another").isEqualByComparingTo("800");
        assertEquals(20L, facts.clientId());
        assertEquals(4, facts.numberOfRepayments());
        assertNull(this.collector.loanFacts(2L));
    }

    @Test
    void datatableValuesComeFromTheNewestRow() {
        this.jdbc.execute("CREATE TABLE visits (id BIGINT, client_id BIGINT, shop_score INT)");
        this.jdbc.execute("CREATE TABLE loan_extra (loan_id BIGINT, purpose VARCHAR(20))");
        this.jdbc.execute("CREATE TABLE office_extra (office_id BIGINT, x INT)");
        this.jdbc.update(
                "INSERT INTO x_registered_table VALUES ('visits', 'm_client'), ('loan_extra', 'm_loan'), ('office_extra', 'm_office')");
        assertNull(value("DT:visits.shop_score"), "no row yet");
        this.jdbc.update("INSERT INTO visits VALUES (3, 20, 30), (1, 20, 10), (4, 21, 40)");
        this.jdbc.update("INSERT INTO loan_extra VALUES (1, 'TRADE')");
        assertEquals(30, value("DT:visits.shop_score"));
        assertEquals("TRADE", value("DT:loan_extra.purpose"));
        assertNull(this.collector.collect(LoanFacts.forClient(20L, 5L), Set.of("DT:loan_extra.purpose")).get("DT:loan_extra.purpose"));

        assertEquals("error.msg.scoring.configuration.datatable.column.unknown", refused("DT:visits.nope"));
        assertEquals("error.msg.scoring.configuration.datatable.not.registered", refused("DT:unknown.x"));
        assertEquals("error.msg.scoring.configuration.datatable.entity.unsupported", refused("DT:office_extra.x"));
        assertEquals("error.msg.scoring.configuration.characteristic.invalid", refused("DT:broken"));
    }

    private String refused(final String code) {
        return assertThrows(ScoringConfigurationException.class, () -> value(code)).getGlobalisationMessageCode();
    }

    private Object value(final String code) {
        return this.collector.collect(new LoanFacts(1L, 20L, 5L, null, null), Set.of(code)).get(code);
    }

    private Map<String, Object> forClient() {
        return this.collector.collect(LoanFacts.forClient(20L, 5L), Set.of());
    }

    private static void number(final String code, final String expected, final Map<String, Object> inputs) {
        assertThat((BigDecimal) inputs.get(code)).as(code).isEqualByComparingTo(expected);
    }

    /** MariaDB and older columns hand dates and flags over in other types than PostgreSQL. */
    @ParameterizedTest
    @CsvSource({ "TIMESTAMP, INT, 1, true", "VARCHAR(30), INT, 0, false", "DATE, VARCHAR(5), true, true", "DATE, VARCHAR(5), no, false" })
    void datesAndFlagsAreReadWhateverTheColumnType(final String dateType, final String flagType, final String flag, final boolean staff) {
        this.jdbc.execute("ALTER TABLE m_client ALTER COLUMN date_of_birth " + dateType);
        this.jdbc.execute("ALTER TABLE m_client ALTER COLUMN is_staff " + flagType);
        this.jdbc.update("UPDATE m_client SET date_of_birth = '1990-12-15', is_staff = '" + flag + "' WHERE id = 20");
        final Map<String, Object> inputs = forClient();
        number("CLIENT_AGE_YEARS", "36", inputs);
        assertEquals(staff, inputs.get("CLIENT_IS_STAFF"));
    }

    @Test
    void anIncomeOfZeroGivesNoRatio() {
        this.jdbc.update("INSERT INTO m_client_income_source VALUES (20, 0, NULL, NULL, 'ACTIVE')");
        final Map<String, Object> inputs = this.collector.collect(new LoanFacts(1L, 20L, 5L, new BigDecimal("1000"), 4), Set.of());
        number("CLIENT_MONTHLY_INCOME", "0", inputs);
        assertNull(inputs.get("LOAN_PRINCIPAL_TO_MONTHLY_INCOME"));
        this.jdbc.update("UPDATE m_client_income_source SET monthly_income = 100");
        assertNull(forClient().get("LOAN_PRINCIPAL_TO_MONTHLY_INCOME"), "a client without a loan");
    }

    @Test
    void aGroupLoanAndALoanWithoutAnAmountYet() {
        this.database.loan(1, null, 100);
        this.jdbc.update("UPDATE m_loan SET principal_amount = NULL, principal_amount_proposed = 800");
        final LoanFacts facts = this.collector.loanFacts(1L);
        assertNull(facts.clientId());
        assertThat(facts.principal()).isEqualByComparingTo("800");
    }

    /** Text from a datatable counts as a number where it is one. */
    @Test
    void valuesAsNumbers() {
        assertThat(ScoringCharacteristics.toNumber(true)).isEqualByComparingTo("1");
        assertThat(ScoringCharacteristics.toNumber(false)).isEqualByComparingTo("0");
        assertThat(ScoringCharacteristics.toNumber(" 7.5 ")).isEqualByComparingTo("7.5");
        assertThat(ScoringCharacteristics.toNumber(7L)).isEqualByComparingTo("7");
        for (final Object none : new Object[] { null, " ", "seven" }) {
            assertNull(ScoringCharacteristics.toNumber(none));
        }
        for (final String code : new String[] { null, "CLIENT_AGE_YEARS", "DT:.x", "DT:visits.", "DT:visits.a b" }) {
            assertThat(ScoringCharacteristics.parseDatatable(code)).isEmpty();
        }
    }
}
