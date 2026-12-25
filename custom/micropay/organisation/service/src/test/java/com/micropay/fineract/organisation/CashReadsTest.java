/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.micropay.fineract.organisation.cashpayout.CashPayoutService;
import com.micropay.fineract.organisation.cashvariance.CashVarianceService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Payout 1 and pay-in 3 are Mary's till in Kampala, payout 2 is in Jinja; the same for shortage 1 and overage 2. */
class CashReadsTest {

    private final OrganisationDatabase db = new OrganisationDatabase();
    private final CashPayoutService payouts = new CashPayoutService(this.db.jdbc, this.db.context, null, null, null, null, null, null, null,
            null, null, null, null);
    private final CashVarianceService variances = new CashVarianceService(this.db.jdbc, this.db.context, null, null, null, null, null, null,
            null, null, null, null, null);

    @SuppressWarnings("unchecked")
    private static List<Long> ids(final Map<String, Object> page) {
        return ((List<Map<String, Object>>) page.get("items")).stream().map(row -> (Long) row.get("id")).toList();
    }

    @Test
    void payoutsAreListedForTheUsersBranches() {
        assertThat(ids(this.payouts.list(null, null, 0, 50))).containsExactly(2L, 1L);
        assertThat(this.payouts.list(null, null, 1, 1)).containsEntry("total", 2L);
        assertThat(ids(this.payouts.list(null, null, 1, 1))).containsExactly(1L);
        assertThat(ids(this.payouts.list("IN", 50L, 5L, 0, 50))).containsExactly(3L);
        assertThat(ids(this.payouts.list(60L, null, 0, 50))).containsExactly(2L);
        this.db.userOf(2, null, 100L, "READ_CASHPAYOUT");
        assertThat(ids(this.payouts.list(null, null, 0, 50))).containsExactly(1L);
        assertThat(ids(this.payouts.list("IN", null, null, 0, 50))).as("reading payouts does not give pay-ins").isEmpty();
        assertThatThrownBy(() -> this.payouts.one(2L)).isInstanceOf(CashPayoutService.CashPayoutNotFoundException.class);
        this.db.userOf(2, 21L, 121L);
        assertThat(ids(this.payouts.list(null, null, 0, 50))).as("without the permission, the user's own").isEmpty();
        assertThat(ids(this.payouts.list("IN", null, null, 0, 50))).containsExactly(3L);
        assertThat(this.payouts.one("IN", 3L)).containsEntry("payee", "Member");
    }

    @Test
    void aPayoutComesWithItsNotes() {
        final Map<String, Object> payout = this.payouts.one(1L);
        assertThat(payout).containsEntry("tellerName", "Kampala till").containsEntry("cashierName", "Akello, Mary")
                .containsEntry("txnDate", "2026-12-05").containsEntry("createdBy", "mary").containsEntry("approvedBy", "office")
                .containsEntry("glAccountCode", "5001").doesNotContainKey("requestJson");
        assertThat(payout.get("createdOn")).asString().startsWith("2026-12-05T08:00");
        assertThat(payout.get("legalTenderLines")).asString().contains("\"quantity\":2");
        assertThatThrownBy(() -> this.payouts.one(3L)).as("a pay-in is no payout")
                .isInstanceOf(CashPayoutService.CashPayoutNotFoundException.class);
    }

    @Test
    void onlyAccountsThatCanTakeTheCashAreOffered() {
        assertThat(this.payouts.expenseAccounts()).extracting(row -> row.get("glCode")).containsExactly("5001");
        assertThat(this.payouts.payInAccounts()).as("fees are income; the loan control and till accounts are left out")
                .extracting(row -> row.get("glCode")).containsExactly("1003", "4001");
    }

    @Test
    void variancesAreListedForTheUsersBranches() {
        assertThat(ids(this.variances.list(null, null, null, null, 0, 50))).containsExactly(2L, 1L);
        assertThat(ids(this.variances.list("approved, cleared", null, null, null, 0, 50))).containsExactly(2L, 1L);
        assertThat(ids(this.variances.list("APPROVED,lost", null, null, null, 0, 50))).containsExactly(1L);
        assertThat(ids(this.variances.list("lost", null, null, null, 0, 50))).hasSize(2);
        assertThat(ids(this.variances.list(null, "overage", null, null, 0, 50))).containsExactly(2L);
        assertThat(ids(this.variances.list(null, null, 50L, 5L, 0, 50))).containsExactly(1L);
        this.db.userOf(3, null, 100L, "READ_CASHVARIANCE");
        assertThat(ids(this.variances.list(null, null, null, null, 0, 50))).containsExactly(2L);
        this.db.userOf(2, 21L, 121L);
        assertThat(this.variances.list(null, null, null, null, 0, 50)).containsEntry("total", 0L);
        assertThatThrownBy(() -> this.variances.one(1L)).isInstanceOf(CashVarianceService.CashVarianceNotFoundException.class);
    }

    @Test
    void aVarianceComesWithWhatWasDoneAboutIt() {
        final Map<String, Object> shortage = this.variances.one(1L);
        assertThat(shortage).containsEntry("declaredBy", "mary").containsEntry("status", "APPROVED");
        assertThat(shortage.get("resolutions")).asString().contains("RECOVER").contains("Till cash").contains("2026-12-06");
        assertThatThrownBy(() -> this.variances.one(99L)).isInstanceOf(CashVarianceService.CashVarianceNotFoundException.class);
        assertThatCode(() -> this.variances.requireExists(1L)).doesNotThrowAnyException();
        assertThatThrownBy(() -> this.variances.requireExists(99L)).isInstanceOf(CashVarianceService.CashVarianceNotFoundException.class);
    }
}
