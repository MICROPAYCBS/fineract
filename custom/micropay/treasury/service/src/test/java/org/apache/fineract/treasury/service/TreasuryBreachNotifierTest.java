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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.notification.service.NotificationWritePlatformService;
import org.apache.fineract.treasury.domain.TreasuryBreach;
import org.apache.fineract.treasury.domain.TreasuryLimit;
import org.apache.fineract.treasury.limits.BreachAction;
import org.apache.fineract.treasury.limits.LimitComparison;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.limits.LimitLevel;
import org.apache.fineract.treasury.limits.LimitMetric;
import org.apache.fineract.treasury.limits.LimitUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

/** The users of the limit's role hear of new and escalated breaches, and of nothing else. */
class TreasuryBreachNotifierTest {

    private final NotificationWritePlatformService notifications = mock(NotificationWritePlatformService.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<NotificationWritePlatformService> provider = mock(ObjectProvider.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TreasuryBreachNotifier notifier = new TreasuryBreachNotifier(this.provider, this.jdbc);
    private final TreasuryLimit limit = LimitFixtures.limit(4L, LimitMetric.RATIO, LimitComparison.MAX, "75", "80", LimitUnit.PERCENT);
    private final TreasuryBreach breach = new TreasuryBreach();

    @BeforeEach
    void setUp() {
        this.limit.setNotifyRoleId(9L);
        this.breach.setId(100L);
        this.breach.setLevel(LimitLevel.HARD);
        this.breach.setScopeLabel("Institution, UGX");
        this.breach.setLastSeenOn(LimitFixtures.AS_OF);
        this.breach.setObservedValue(new BigDecimal("81.5000"));
        this.breach.setHardLevel(new BigDecimal("80.00"));
        this.breach.setUnit(LimitUnit.PERCENT);
        when(this.provider.getIfAvailable()).thenReturn(this.notifications);
        when(this.jdbc.queryForList(anyString(), eq(Long.class), eq(9L))).thenReturn(List.of(5L, 6L));
    }

    @Test
    void newAndEscalatedBreachesGoToTheRole() {
        assertThat(this.notifier.notify(this.limit, this.breach, BreachAction.CREATED, 7L)).isEqualTo(2);
        verify(this.notifications).notify(List.of(5L, 6L), "treasuryBreach", 100L, "breachCreated", 7L,
                "New HARD breach of treasury limit L4 (Limit 4) by Institution, UGX on 2026-10-16: 81.5 against 80 percent", true);
        assertThat(this.notifier.notify(this.limit, this.breach, BreachAction.ESCALATED, 7L)).isEqualTo(2);
        verify(this.notifications).notify(any(), any(), any(), eq("breachEscalated"), any(), any(), eq(true));
    }

    @Test
    void nobodyIsNotifiedOtherwise() {
        assertThat(this.notifier.notify(this.limit, this.breach, BreachAction.REPEATED, 7L)).isZero();
        assertThat(this.notifier.notify(this.limit, this.breach, BreachAction.CLEARED, 7L)).isZero();
        assertThat(this.notifier.roleUsers(null)).isEmpty();
        assertThat(this.notifier.notifyUsers(List.of(), "x", 1L, "a", 7L, "text")).isZero();
        this.limit.setNotifyRoleId(null);
        assertThat(this.notifier.notify(this.limit, this.breach, BreachAction.CREATED, 7L)).isZero();
        this.limit.setNotifyRoleId(9L);
        when(this.provider.getIfAvailable()).thenReturn(null);
        assertThat(this.notifier.notify(this.limit, this.breach, BreachAction.CREATED, 7L)).isZero();
        verifyNoInteractions(this.notifications);
    }

    @Test
    void theTextFitsTheNotificationColumn() {
        this.breach.setObservedValue(null);
        this.breach.setHardLevel(null);
        this.breach.setUnit(null);
        assertThat(TreasuryBreachNotifier.content(this.limit, this.breach, BreachAction.ESCALATED)).startsWith("Escalated to HARD")
                .endsWith(": no value");
        this.limit.setName("x".repeat(600));
        assertThat(TreasuryBreachNotifier.content(this.limit, this.breach, BreachAction.CREATED)).hasSize(500);
        this.notifier.notifyUsers(List.of(5L), "x", 1L, "a", 7L, "y".repeat(600));
        final ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(this.notifications).notify(any(), any(), any(), any(), any(), text.capture(), eq(true));
        assertThat(text.getValue()).hasSize(500);
    }
}
