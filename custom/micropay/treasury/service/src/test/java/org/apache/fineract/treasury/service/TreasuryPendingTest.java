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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.apache.fineract.treasury.data.TreasuryAccountData;
import org.apache.fineract.treasury.data.TreasuryPositionData;
import org.apache.fineract.treasury.service.TreasuryBalanceReader.Pending;
import org.junit.jupiter.api.Test;

class TreasuryPendingTest {

    @Test
    void pendingAmountsAdd() {
        final Pending total = new Pending(new BigDecimal("100"), BigDecimal.ZERO).plus(new Pending(BigDecimal.ZERO, new BigDecimal("40")))
                .plus(Pending.NONE);

        assertEquals(new BigDecimal("100"), total.in());
        assertEquals(new BigDecimal("40"), total.out());
    }

    @Test
    void projectedBalanceUsesPendingButLevelUsesTheGlBalance() {
        final TreasuryAccountData account = new TreasuryAccountData(1L, "VAULT", "Vault", "VAULT", 10L, "1101", "Vault", 1L, "Head Office",
                "UGX", null, null, new BigDecimal("100"), new BigDecimal("1000"), "ACTIVE", null, null);

        final TreasuryPositionData position = TreasuryPositionCalculator.position(account, new BigDecimal("900"), new BigDecimal("300"),
                new BigDecimal("50"), null);

        assertEquals(new BigDecimal("1150"), position.projectedBalance());
        assertEquals("OK", position.levelStatus());
        assertEquals(new BigDecimal("300"), position.pendingIn());
        assertEquals(new BigDecimal("50"), position.pendingOut());
    }
}
