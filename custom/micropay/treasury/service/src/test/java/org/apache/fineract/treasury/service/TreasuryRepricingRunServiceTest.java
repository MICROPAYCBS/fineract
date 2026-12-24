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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.treasury.data.TreasuryRepricingData;
import org.apache.fineract.treasury.domain.TreasuryCoreCapital;
import org.apache.fineract.treasury.domain.TreasuryRun;
import org.apache.fineract.treasury.domain.TreasuryRunLine;
import org.apache.fineract.treasury.domain.TreasuryRunLineRepository;
import org.apache.fineract.treasury.domain.TreasuryRunRepricingBucket;
import org.apache.fineract.treasury.domain.TreasuryRunRepricingBucketRepository;
import org.apache.fineract.treasury.domain.TreasuryRunRepricingShock;
import org.apache.fineract.treasury.domain.TreasuryRunRepricingShockRepository;
import org.apache.fineract.treasury.liquidity.Assumptions;
import org.apache.fineract.treasury.liquidity.Bucket;
import org.apache.fineract.treasury.liquidity.LadderContext;
import org.apache.fineract.treasury.liquidity.LadderSourceCode;
import org.apache.fineract.treasury.repricing.RateType;
import org.apache.fineract.treasury.repricing.RepricingPosition;
import org.apache.fineract.treasury.repricing.RepricingSide;
import org.apache.fineract.treasury.repricing.RepricingSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

class TreasuryRepricingRunServiceTest {

    private static final LocalDate AS_OF = LocalDate.of(2026, 10, 16);

    private final TreasuryRunLineRepository lineRepository = mock(TreasuryRunLineRepository.class);
    private final TreasuryRunRepricingBucketRepository bucketRepository = mock(TreasuryRunRepricingBucketRepository.class);
    private final TreasuryRunRepricingShockRepository shockRepository = mock(TreasuryRunRepricingShockRepository.class);
    private final TreasuryFxPositionService positions = mock(TreasuryFxPositionService.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final RepricingSource source = mock(RepricingSource.class);
    private final TreasuryRepricingRunService service = new TreasuryRepricingRunService(List.of(this.source), this.lineRepository,
            this.bucketRepository, this.shockRepository, this.positions, this.jdbc);

    @Test
    void aRunStoresItsLinesGapsAndShocksAndReadsThemBack() {
        final List<TreasuryRunLine> lines = new ArrayList<>();
        final List<TreasuryRunRepricingBucket> buckets = new ArrayList<>();
        final List<TreasuryRunRepricingShock> shocks = new ArrayList<>();
        when(this.lineRepository.save(any())).thenAnswer(call -> lines.add(call.getArgument(0)) ? call.getArgument(0) : null);
        when(this.bucketRepository.save(any())).thenAnswer(call -> buckets.add(call.getArgument(0)) ? call.getArgument(0) : null);
        when(this.shockRepository.save(any())).thenAnswer(call -> shocks.add(call.getArgument(0)) ? call.getArgument(0) : null);
        totals("10000", "-6000");
        final TreasuryCoreCapital capital = new TreasuryCoreCapital();
        capital.setAmount(new BigDecimal("1000"));
        when(this.positions.coreCapital(AS_OF)).thenReturn(Optional.of(capital));
        final LadderContext context = new LadderContext(AS_OF, "UGX", null,
                List.of(new Bucket(1, "ON", "Overnight", 0, 1), new Bucket(2, "Y1_PLUS", "Over 1 year", 366, null)),
                new Assumptions(List.of()), 2);
        when(this.source.positions(context)).thenReturn(List.of(position("L".repeat(200), RepricingSide.ASSET, RateType.FLOATING, "600"),
                position("Deposits", RepricingSide.LIABILITY, RateType.FIXED, "1000"),
                position(null, RepricingSide.ASSET, RateType.NON_SENSITIVE, "50"),
                position(null, RepricingSide.LIABILITY, RateType.NON_SENSITIVE, "30")));
        final TreasuryRun run = new TreasuryRun();
        run.setId(7L);
        run.setAsOfDate(AS_OF);
        run.setCurrencyCode("UGX");

        this.service.compute(run, context, TreasuryRepricingRunService.DEFAULT_SHOCKS);

        assertThat(run.getTotalAssets()).isEqualByComparingTo("10000");
        assertThat(run.getTotalLiabilities()).isEqualByComparingTo("6000");
        assertThat(run.getCoreCapital()).isEqualByComparingTo("1000");
        assertThat(lines).hasSize(4).allSatisfy(l -> assertThat(l.getRunId()).isEqualTo(7L));
        assertThat(lines.getFirst().getProductName()).hasSize(150);
        assertThat(lines.get(1).getOutflow()).isEqualByComparingTo("1000");
        assertThat(lines.get(1).getContractual()).isEqualByComparingTo("-1000");
        assertThat(buckets.getFirst().getRsaFloating()).isEqualByComparingTo("600");
        assertThat(buckets.getFirst().getRslFixed()).isEqualByComparingTo("1000");
        assertThat(buckets.getFirst().getGap()).isEqualByComparingTo("-400");

        when(this.lineRepository.findByRunIdOrderByBucketSeqAscIdAsc(7L)).thenReturn(lines);
        when(this.bucketRepository.findByRunIdOrderByBucketSeqAsc(7L)).thenReturn(buckets);
        when(this.shockRepository.findByRunIdOrderByShockBpDesc(7L)).thenReturn(shocks);
        final TreasuryRepricingData data = this.service.data(run);
        assertThat(data.rsa()).isEqualByComparingTo("600");
        assertThat(data.rsl()).isEqualByComparingTo("1000");
        assertThat(data.nonSensitiveAssets()).isEqualByComparingTo("50");
        assertThat(data.nonSensitiveLiabilities()).isEqualByComparingTo("30");
        assertThat(data.cumulativeGapYear()).isEqualByComparingTo("-400");
        assertThat(data.shocks()).extracting(TreasuryRepricingData.Shock::shockBp).containsExactly(200, -200);
        assertThat(data.shocks().getFirst().deltaNii()).as("liabilities reprice up first").isEqualByComparingTo("-7.99");
        assertThat(data.shocks().getFirst().earPercent()).isEqualByComparingTo("0.799");
        assertThat(data.breakdown()).filteredOn(b -> b.bucketCode() == null).extracting(TreasuryRepricingData.Breakdown::side)
                .containsExactlyInAnyOrder("ASSET", "LIABILITY");
    }

    @Test
    void deletingARunRemovesItsBucketsAndShocks() {
        this.service.deleteRun(7L);

        verify(this.bucketRepository).deleteByRunId(7L);
        verify(this.shockRepository).deleteByRunId(7L);
    }

    private static RepricingPosition position(final String product, final RepricingSide side, final RateType type, final String amount) {
        return new RepricingPosition(LadderSourceCode.LOANS, "LINE", 1L, product, side, type, AS_OF, null, new BigDecimal(amount));
    }

    private void totals(final String assets, final String liabilities) {
        doAnswer(call -> {
            for (final int classification : new int[] { 1, 2 }) {
                final ResultSet rs = mock(ResultSet.class);
                when(rs.getInt("classification_enum")).thenReturn(classification);
                when(rs.getBigDecimal("dc")).thenReturn(new BigDecimal(classification == 1 ? assets : liabilities));
                call.<RowCallbackHandler>getArgument(2).processRow(rs);
            }
            return null;
        }).when(this.jdbc).query(anyString(), any(SqlParameterSource.class), any(RowCallbackHandler.class));
    }
}
