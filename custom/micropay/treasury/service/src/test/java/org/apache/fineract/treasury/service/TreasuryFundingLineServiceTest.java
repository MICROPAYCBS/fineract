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

import static org.apache.fineract.treasury.service.StoredEntities.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryFundingLineData;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyRepository;
import org.apache.fineract.treasury.domain.TreasuryFundingLine;
import org.apache.fineract.treasury.domain.TreasuryFundingLineRepository;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.serialization.TreasuryStressDataValidator;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The register of funding lines: what is available, when it counts, and updates laid over the line. */
class TreasuryFundingLineServiceTest {

    private static final String LINE = """
            {"code": "%s", "name": "Line", "sourceType": "%s", "currencyCode": "%s", "committedAmount": 500, "drawnAmount": 120,
             "daysToAccess": 5, "expiryDate": "2026-12-31", "counterpartyId": 8, "ownerUserId": 41, "ownerName": "Treasurer",
             "description": "Bank line"}""";

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryFundingLineRepository lines = mock(TreasuryFundingLineRepository.class);
    private final TreasuryCounterpartyRepository counterparties = mock(TreasuryCounterpartyRepository.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final AppUserRepository users = mock(AppUserRepository.class);
    private final TreasuryFundingLineService service = new TreasuryFundingLineService(new TreasuryStressDataValidator(new FromJsonHelper()),
            this.actor, this.lines, this.counterparties, this.lookup, this.users);

    @BeforeEach
    void setUp() {
        StoredEntities.setTenant();
        when(this.actor.userId(any())).thenReturn(7L);
        final List<TreasuryFundingLine> stored = StoredEntities.keep(this.lines);
        when(this.lines.findByCode(anyString()))
                .thenAnswer(call -> stored.stream().filter(l -> l.getCode().equals(call.getArgument(0))).findFirst());
        when(this.lines.findAllByOrderByCodeAsc()).thenReturn(stored);
        when(this.lookup.isOrganisationCurrency("UGX")).thenReturn(true);
        when(this.lookup.isOrganisationCurrency("USD")).thenReturn(true);
        when(this.counterparties.existsById(8L)).thenReturn(true);
        when(this.users.existsById(41L)).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void whatIsAvailableAndWhetherItCounts() {
        final Long committed = create("A", "COMMITTED_LINE_RECEIVED", "UGX");
        final TreasuryFundingLineData line = this.service.retrieveOne(committed);
        assertThat(line.availableAmount()).as("committed less drawn").isEqualByComparingTo("380");
        assertThat(line.includeInCapacity()).as("committed lines received do").isTrue();
        assertThat(this.service.retrieveOne(create("B", "UNCOMMITTED_LINE", "UGX")).includeInCapacity()).isFalse();
        assertRefused("funding.line.code.exists", () -> create("a", "REPO_BOU", "UGX"));
    }

    @Test
    void anUpdateKeepsWhatIsNotSent() {
        final Long id = create("A", "COMMITTED_LINE_RECEIVED", "UGX");
        this.service.update(id, JsonCommand.from("{\"availableAmount\": 300}"));
        assertThat(this.service.retrieveOne(id).availableAmount()).isEqualByComparingTo("300");
        this.service.update(id, JsonCommand.from("{\"includeInCapacity\": false, \"ownerName\": null}"));
        TreasuryFundingLineData line = this.service.retrieveOne(id);
        assertThat(line.availableAmount()).isEqualByComparingTo("300");
        assertThat(line.includeInCapacity()).isFalse();
        assertThat(line.ownerName()).isNull();
        assertThat(line.ownerUserId()).isEqualTo(41L);
        assertThat(line.counterpartyId()).isEqualTo(8L);
        assertThat(line.expiryDate()).isEqualTo("2026-12-31");
        assertThat(line.description()).isEqualTo("Bank line");
        assertThat(line.lastModifiedBy()).isEqualTo(7L);
        this.service.update(id, JsonCommand.from("{\"availableAmount\": null}"));
        line = this.service.retrieveOne(id);
        assertThat(line.availableAmount()).as("worked out again").isEqualByComparingTo("380");
        assertThat(line.includeInCapacity()).isFalse();
    }

    @Test
    void aLineCountsUntilTheDayItExpires() {
        final TreasuryFundingLine line = this.service.find(create("A", "COMMITTED_LINE_RECEIVED", "UGX"));
        line.setExpiryDate(LimitFixtures.AS_OF);
        assertThat(TreasuryFundingLineService.availableOn(line, "UGX", LimitFixtures.AS_OF)).isTrue();
        assertThat(TreasuryFundingLineService.availableOn(line, "UGX", LimitFixtures.AS_OF.plusDays(1))).isFalse();
        assertThat(TreasuryFundingLineService.availableOn(line, "USD", LimitFixtures.AS_OF)).isFalse();
        this.service.update(line.getId(), JsonCommand.from("{\"status\": \"INACTIVE\"}"));
        assertThat(TreasuryFundingLineService.availableOn(line, "UGX", LimitFixtures.AS_OF)).isFalse();
    }

    @Test
    void whatALineRefersToMustExist() {
        assertRefused("funding.line.currency.invalid", () -> create("A", "REPO_BOU", "KES"));
        when(this.users.existsById(41L)).thenReturn(false);
        assertRefused("funding.line.owner.not.found", () -> create("A", "REPO_BOU", "UGX"));
        when(this.counterparties.existsById(8L)).thenReturn(false);
        assertRefused("funding.line.counterparty.not.found", () -> create("A", "REPO_BOU", "UGX"));
        assertRefused("funding.line.not.found", () -> this.service.retrieveOne(99L));
    }

    @Test
    void theListByCurrencyAndStatus() {
        create("A", "REPO_BOU", "UGX");
        final Long dollars = create("B", "REPO_BOU", "USD");
        this.service.update(dollars, JsonCommand.from("{\"status\": \"CLOSED\"}"));
        assertThat(this.service.retrieveAll(null, null)).hasSize(2);
        assertThat(this.service.retrieveAll(" usd ", null)).extracting(TreasuryFundingLineData::code).containsExactly("B");
        assertThat(this.service.retrieveAll(null, "active")).extracting(TreasuryFundingLineData::code).containsExactly("A");
        assertThat(this.service.retrieveAll("UGX", "CLOSED")).isEmpty();
    }

    private Long create(final String code, final String type, final String currency) {
        return this.service.create(JsonCommand.from(LINE.formatted(code, type, currency))).getResourceId();
    }
}
