/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glbalance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSourceServiceFactory;
import org.apache.fineract.portfolio.accounting.glbalance.domain.GlBalanceSnapshotRepository;
import org.apache.fineract.portfolio.accounting.glbalance.domain.GlBalanceSnapshotTrackingRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GlBalanceSnapshotWritePlatformServiceImplTest {

    @Mock
    private RoutingDataSourceServiceFactory dataSourceServiceFactory;
    @Mock
    private GlBalanceSnapshotRepository glBalanceSnapshotRepository;
    @Mock
    private GlBalanceSnapshotTrackingRepository glBalanceSnapshotTrackingRepository;
    @Mock
    private MicropayConfigurationService micropayConfigurationService;
    @Mock
    private FineractPlatformTenantConnection fineractPlatformTenantConnection;

    @InjectMocks
    private GlBalanceSnapshotWritePlatformServiceImpl underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil
                .setTenant(new FineractPlatformTenant(1L, "default", "Default Tenant", "default", fineractPlatformTenantConnection));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void updateSnapshotsIncrementally_ReturnsZeroWhenTargetDateBeforeFallback() {
        final LocalDate businessDate = LocalDate.of(2010, 1, 1);
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.COB_DATE, businessDate.minusDays(1), BusinessDateType.BUSINESS_DATE, businessDate)));

        final int rows = underTest.updateSnapshotsIncrementally(1L);

        assertEquals(0, rows);
    }

    @Test
    void backfillSnapshots_ReturnsZeroWhenTargetDateBeforeFallback() {
        final LocalDate businessDate = LocalDate.of(2010, 1, 1);
        ThreadLocalContextUtil.setBusinessDates(
                new HashMap<>(Map.of(BusinessDateType.COB_DATE, businessDate.minusDays(1), BusinessDateType.BUSINESS_DATE, businessDate)));

        final int rows = underTest.backfillSnapshots(1L);

        assertEquals(0, rows);
    }
}
