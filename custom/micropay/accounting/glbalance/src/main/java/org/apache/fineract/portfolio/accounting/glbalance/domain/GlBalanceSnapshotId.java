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

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class GlBalanceSnapshotId implements Serializable {

    @Column(name = "snapshot_date", nullable = false)
    private LocalDate snapshotDate;

    @Column(name = "snapshot_granularity", nullable = false, length = 10)
    private String snapshotGranularity;

    @Column(name = "office_id", nullable = false)
    private Long officeId;

    @Column(name = "department_id", nullable = false)
    private Long departmentId;

    @Column(name = "gl_account_id", nullable = false)
    private Long glAccountId;

    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Override
    public boolean equals(final Object obj) {
        if (!(obj instanceof GlBalanceSnapshotId other)) {
            return false;
        }
        return Objects.equals(snapshotDate, other.snapshotDate) && Objects.equals(snapshotGranularity, other.snapshotGranularity)
                && Objects.equals(officeId, other.officeId) && Objects.equals(departmentId, other.departmentId)
                && Objects.equals(glAccountId, other.glAccountId) && Objects.equals(currencyCode, other.currencyCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(snapshotDate, snapshotGranularity, officeId, departmentId, glAccountId, currencyCode);
    }
}
