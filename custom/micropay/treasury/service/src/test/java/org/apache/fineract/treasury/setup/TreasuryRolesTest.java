/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.setup;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The default roles split making from approving. */
class TreasuryRolesTest {

    private static TreasuryRoles.Role role(final String name) {
        return TreasuryRoles.ROLES.stream().filter(r -> r.name().equals(name)).findFirst().orElseThrow();
    }

    private static TreasuryRoles.Permission p(final String grouping, final String code, final String entity, final String action) {
        return new TreasuryRoles.Permission(grouping, code, entity, action);
    }

    @Test
    void theDealerMakesDealsButApprovesNothing() {
        final TreasuryRoles.Role dealer = role("Treasury dealer");
        assertTrue(TreasuryRoles.grants(dealer, p("treasury", "CREATE_TREASURYDEAL", "TREASURYDEAL", "CREATE")));
        assertTrue(TreasuryRoles.grants(dealer, p("treasury_fx", "CREATE_TREASURYFXRATE", "TREASURYFXRATE", "CREATE")));
        assertFalse(TreasuryRoles.grants(dealer, p("treasury", "APPROVE_TREASURYDEAL", "TREASURYDEAL", "APPROVE")));
        assertFalse(TreasuryRoles.grants(dealer, p("treasury", "CREATE_TREASURYDEAL_CHECKER", "TREASURYDEAL", "CREATE_CHECKER")));
        assertFalse(TreasuryRoles.grants(dealer, p("treasury", "SETTLE_TREASURYDEAL", "TREASURYDEAL", "SETTLE")));
    }

    @Test
    void theApproverChecksAndApprovesButMakesNothing() {
        final TreasuryRoles.Role approver = role("Treasury approver");
        assertTrue(TreasuryRoles.grants(approver, p("treasury", "CREATE_TREASURYDEAL_CHECKER", "TREASURYDEAL", "CREATE_CHECKER")));
        assertTrue(TreasuryRoles.grants(approver, p("treasury", "APPROVE_TREASURYTRANSFER", "TREASURYTRANSFER", "APPROVE")));
        assertFalse(TreasuryRoles.grants(approver, p("treasury", "CREATE_TREASURYDEAL", "TREASURYDEAL", "CREATE")));
    }

    @Test
    void everyRoleReadsTreasuryAndItsReportsOnly() {
        for (final TreasuryRoles.Role r : TreasuryRoles.ROLES) {
            assertTrue(TreasuryRoles.grants(r, p("treasury_risk", "READ_TREASURYRUN", "TREASURYRUN", "READ")));
            assertTrue(TreasuryRoles.grants(r, p("report", "READ_Treasury Maturity Ladder", "Treasury Maturity Ladder", "READ")));
            assertFalse(TreasuryRoles.grants(r, p("report", "READ_Loan Summary", "Loan Summary", "READ")));
            assertFalse(TreasuryRoles.grants(r, p("portfolio", "CREATE_LOAN", "LOAN", "CREATE")));
        }
        assertTrue(TreasuryRoles.grants(role("Treasury risk and compliance"),
                p("treasury_risk", "APPLYTEMPLATE_TREASURYSETUP", "TREASURYSETUP", "APPLYTEMPLATE")));
        assertTrue(role("Trust and reconciliation officer").pspOnly());
    }
}
