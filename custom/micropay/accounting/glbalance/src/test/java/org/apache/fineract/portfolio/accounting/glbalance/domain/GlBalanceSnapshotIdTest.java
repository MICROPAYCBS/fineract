/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glbalance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class GlBalanceSnapshotIdTest {

    private static final Consumer<GlBalanceSnapshotId> UNCHANGED = id -> id.setOfficeId(1L);

    @Test
    void twoIdsAreEqualOnlyWhenEveryPartMatches() {
        assertThat(id(UNCHANGED)).isEqualTo(id(UNCHANGED)).hasSameHashCodeAs(id(UNCHANGED)).isNotEqualTo("id");

        final List<Consumer<GlBalanceSnapshotId>> changes = List.of(id -> id.setSnapshotDate(LocalDate.of(2026, 2, 28)),
                id -> id.setSnapshotGranularity("DAILY"), id -> id.setOfficeId(9L), id -> id.setDepartmentId(9L),
                id -> id.setGlAccountId(9L), id -> id.setCurrencyCode("UGX"));
        assertThat(changes).allSatisfy(change -> assertThat(id(change)).isNotEqualTo(id(UNCHANGED)));
    }

    private static GlBalanceSnapshotId id(final Consumer<GlBalanceSnapshotId> change) {
        final GlBalanceSnapshotId id = new GlBalanceSnapshotId();
        id.setSnapshotDate(LocalDate.of(2026, 1, 31));
        id.setSnapshotGranularity("MONTHLY");
        id.setOfficeId(1L);
        id.setDepartmentId(0L);
        id.setGlAccountId(3L);
        id.setCurrencyCode("USD");
        change.accept(id);
        return id;
    }
}
