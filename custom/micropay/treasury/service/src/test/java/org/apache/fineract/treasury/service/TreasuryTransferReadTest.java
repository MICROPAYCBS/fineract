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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryTransferData;
import org.apache.fineract.treasury.exception.TreasuryTransferNotFoundException;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.service.TreasuryTransferReadPlatformService.TransferFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** The lists of transfers between treasury accounts, with the service's own SQL. */
class TreasuryTransferReadTest {

    private static final LocalDate TODAY = LimitFixtures.AS_OF;

    private JdbcTemplate db;
    private TreasuryTransferReadPlatformService service;

    @BeforeEach
    void setUp() {
        StoredEntities.setTenant();
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("treasury-schema.sql")).execute(source);
        this.db = new JdbcTemplate(source);
        this.service = new TreasuryTransferReadPlatformService(new NamedParameterJdbcTemplate(source));
        this.db.update("DELETE FROM m_treasury_account");
        account(1L, "HQ-VAULT", 1L);
        account(2L, "GULU-TILL", 2L);
        account(3L, "HQ-BANK", 1L);
        transfer(10L, 1L, 2L, "SENT", TODAY.minusDays(1), TODAY.minusDays(1));
        transfer(11L, 2L, 1L, "SENT", TODAY.minusDays(5), TODAY.minusDays(4));
        transfer(12L, 1L, 3L, "RECEIVED", TODAY.minusDays(1), TODAY.minusDays(1));
        transfer(13L, 3L, 1L, "REQUESTED", TODAY, null);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void theNewestTransferComesFirst() {
        assertThat(ids(new TransferFilter(null, null, null, null, null))).containsExactly(13L, 12L, 10L, 11L);
        assertThat(ids(new TransferFilter(" ", null, null, null, null))).hasSize(4);
    }

    @Test
    void transfersAreFilteredByEitherSideAndByTheDaysGiven() {
        assertThat(ids(new TransferFilter(" sent ", null, null, null, null))).containsExactly(10L, 11L);
        assertThat(ids(new TransferFilter(null, 2L, null, null, null))).containsExactly(10L, 11L);
        assertThat(ids(new TransferFilter(null, null, 2L, null, null))).containsExactly(10L, 11L);
        assertThat(ids(new TransferFilter(null, null, null, TODAY.minusDays(1), TODAY.minusDays(1)))).containsExactly(12L, 10L);
        assertThat(ids(new TransferFilter("SENT", 1L, 2L, TODAY.minusDays(5), TODAY.minusDays(2)))).containsExactly(11L);
    }

    @Test
    void whatIsOnTheWayIsListedLongestFirst() {
        assertThat(this.service.retrieveInTransit(null)).extracting(TreasuryTransferData::id).containsExactly(11L, 10L);
        assertThat(this.service.retrieveInTransit(null)).extracting(TreasuryTransferData::daysInTransit).containsExactly(4L, 1L);
        assertThat(this.service.retrieveInTransit(9L)).isEmpty();
    }

    @Test
    void oneTransferHasBothAccountsAndNothingThatHasNotHappened() {
        final TreasuryTransferData sent = this.service.retrieveTransfer(10L);
        assertThat(sent.fromAccountCode()).isEqualTo("HQ-VAULT");
        assertThat(sent.toAccountCode()).isEqualTo("GULU-TILL");
        assertThat(sent.toOfficeId()).isEqualTo(2L);
        assertThat(sent.amount()).isEqualByComparingTo("500");
        assertThat(sent.receivedBy()).isNull();
        assertThat(sent.receivedOnDate()).isNull();
        assertThat(this.service.retrieveTransfer(12L).daysInTransit()).as("it has arrived").isNull();
        assertThatThrownBy(() -> this.service.retrieveTransfer(99L)).isInstanceOf(TreasuryTransferNotFoundException.class);
    }

    private List<Long> ids(final TransferFilter filter) {
        return this.service.retrieveTransfers(filter).stream().map(TreasuryTransferData::id).toList();
    }

    private void account(final Long id, final String code, final Long officeId) {
        this.db.update("INSERT INTO m_treasury_account (id, code, office_id, currency_code) VALUES (?, ?, ?, 'UGX')", id, code, officeId);
    }

    private void transfer(final Long id, final Long from, final Long to, final String status, final LocalDate date,
            final LocalDate sentOn) {
        this.db.update("INSERT INTO m_treasury_transfer (id, from_account_id, to_account_id, amount, currency_code, transfer_date, status, "
                + "requested_by, sent_on_date) VALUES (?, ?, ?, 500, 'UGX', ?, ?, 7, ?)", id, from, to, date, status, sentOn);
    }
}
