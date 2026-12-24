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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.treasury.data.TreasuryBreachData;
import org.apache.fineract.treasury.domain.TreasuryBreach;
import org.apache.fineract.treasury.domain.TreasuryBreachComment;
import org.apache.fineract.treasury.domain.TreasuryBreachCommentRepository;
import org.apache.fineract.treasury.domain.TreasuryBreachRepository;
import org.apache.fineract.treasury.limits.BreachStatus;
import org.apache.fineract.treasury.limits.LimitLevel;
import org.apache.fineract.treasury.limits.LimitMetric;
import org.apache.fineract.treasury.limits.LimitScopeType;
import org.apache.fineract.treasury.limits.LimitUnit;
import org.apache.fineract.treasury.serialization.TreasuryLimitDataValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** The breach list and its filters. */
class TreasuryBreachReadTest {

    private final TreasuryBreachRepository breaches = mock(TreasuryBreachRepository.class);
    private final TreasuryBreachCommentRepository comments = mock(TreasuryBreachCommentRepository.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final TreasuryBreachService service = new TreasuryBreachService(new TreasuryLimitDataValidator(new FromJsonHelper()),
            mock(TreasuryActor.class), this.breaches, this.comments, this.jdbc);

    @BeforeEach
    void setUp() {
        final TreasuryBreach breach = new TreasuryBreach();
        breach.setId(100L);
        breach.setMetric(LimitMetric.RATIO);
        breach.setScopeType(LimitScopeType.INSTITUTION);
        breach.setLevel(LimitLevel.HARD);
        breach.setUnit(LimitUnit.PERCENT);
        breach.setStatus(BreachStatus.OPEN);
        final TreasuryBreachComment comment = new TreasuryBreachComment();
        comment.setKind("USER");
        comment.setComment("Looking into it");
        when(this.breaches.findById(100L)).thenReturn(Optional.of(breach));
        when(this.comments.findByBreachIdOrderByIdAsc(100L)).thenReturn(List.of(comment));
        when(this.jdbc.queryForList(anyString(), any(MapSqlParameterSource.class), eq(Long.class))).thenReturn(List.of(100L));
    }

    @Test
    void oneBreachHasItsCommentsAndTheListDoesNot() {
        assertThat(this.service.retrieveOne(100L).comments()).extracting(TreasuryBreachData.Comment::comment)
                .containsExactly("Looking into it");
        assertThat(this.service.retrieveAll(null, null, null, null, null, null, null, null, null)).singleElement().satisfies(b -> {
            assertThat(b.level()).isEqualTo("HARD");
            assertThat(b.lastLevel()).isNull();
            assertThat(b.comments()).isEmpty();
        });
        assertThat(query().getParameterNames()).isEmpty();
    }

    @Test
    void aPeriodFindsTheBreachesSeenDuringIt() {
        this.service.retrieveAll(" open ", "ratio", 4L, "hard", "ugx", " ", 3L, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 16));
        final MapSqlParameterSource params = query();
        assertThat(params.getValues()).containsEntry("status", "OPEN").containsEntry("metric", "RATIO").containsEntry("level_hit", "HARD")
                .containsEntry("currency_code", "UGX").containsEntry("limitId", 4L).containsEntry("scopeId", 3L)
                .doesNotContainKey("scope_type");
        final ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(this.jdbc).queryForList(sql.capture(), any(MapSqlParameterSource.class), eq(Long.class));
        assertThat(sql.getValue()).contains("last_seen_on >= :from", "first_seen_on <= :to");
    }

    private MapSqlParameterSource query() {
        final ArgumentCaptor<MapSqlParameterSource> params = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(this.jdbc).queryForList(anyString(), params.capture(), eq(Long.class));
        return params.getValue();
    }
}
