/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;

class FraudEngineAccessTest {

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void allFunctionsMayDoEverything() {
        final AppUser user = user("ALL_FUNCTIONS");
        for (FraudEngineAccess access : FraudEngineAccess.values()) {
            assertDoesNotThrow(() -> access.check(user), access.name());
        }
    }

    @Test
    void allFunctionsReadPassesTheReadRulesOnly() {
        final AppUser user = user("ALL_FUNCTIONS_READ");
        allowed(user, FraudEngineAccess.READ_ALERTS, FraudEngineAccess.READ_ALERT, FraudEngineAccess.CHECK_WATCHLIST,
                FraudEngineAccess.READ_RULES_STATUS);
        denied(user, FraudEngineAccess.UPDATE_ALERT, FraudEngineAccess.REFRESH_WATCHLIST, FraudEngineAccess.REFRESH_RULES);
    }

    @Test
    void readFraudHoldHeldExplicitlyMayWorkOnAlertsAndReloadTheLists() {
        final AppUser user = user("READ_FRAUD_HOLD");
        allowed(user, FraudEngineAccess.READ_ALERTS, FraudEngineAccess.READ_ALERT, FraudEngineAccess.UPDATE_ALERT,
                FraudEngineAccess.REFRESH_WATCHLIST, FraudEngineAccess.CHECK_WATCHLIST);
        denied(user, FraudEngineAccess.READ_RULES_STATUS, FraudEngineAccess.REFRESH_RULES);
    }

    @Test
    void fiaReportersMayOpenAndCloseAlertsButNotList() {
        final AppUser user = user("MARKSUBMITTED_FIAREPORT");
        allowed(user, FraudEngineAccess.READ_ALERT, FraudEngineAccess.UPDATE_ALERT);
        denied(user, FraudEngineAccess.READ_ALERTS, FraudEngineAccess.REFRESH_WATCHLIST, FraudEngineAccess.CHECK_WATCHLIST);

        final AppUser reader = user("READ_FIAREPORT");
        allowed(reader, FraudEngineAccess.READ_ALERT);
        denied(reader, FraudEngineAccess.UPDATE_ALERT, FraudEngineAccess.READ_ALERTS);
    }

    @Test
    void onboardingMayScreenANameOnly() {
        for (String code : List.of("CREATE_CLIENT", "CREATE_CLIENTUBO", "UPDATE_CLIENTUBO", "CREATE_CLIENTBLACKLIST",
                "UPDATE_CLIENTBLACKLIST")) {
            final AppUser user = user(code);
            allowed(user, FraudEngineAccess.CHECK_WATCHLIST);
            denied(user, FraudEngineAccess.READ_ALERTS, FraudEngineAccess.REFRESH_WATCHLIST);
        }
    }

    @Test
    void ruleApproversMayRefreshTheEngineRules() {
        allowed(user("APPROVE_FRAUDRULESET"), FraudEngineAccess.REFRESH_RULES);
        allowed(user("CANCEL_FRAUDRULESET"), FraudEngineAccess.REFRESH_RULES);
        allowed(user("READ_FRAUDRULESET"), FraudEngineAccess.READ_RULES_STATUS, FraudEngineAccess.REFRESH_RULES);
        denied(user("APPROVE_FRAUDRULESET"), FraudEngineAccess.READ_RULES_STATUS, FraudEngineAccess.READ_ALERTS);
    }

    @Test
    void noPermissionNoAccess() {
        final AppUser user = user("READ_CLIENT");
        denied(user, FraudEngineAccess.values());
    }

    private static void allowed(AppUser user, FraudEngineAccess... rules) {
        for (FraudEngineAccess access : rules) {
            assertDoesNotThrow(() -> access.check(user), access.name());
        }
    }

    private static void denied(AppUser user, FraudEngineAccess... rules) {
        for (FraudEngineAccess access : rules) {
            assertThrows(NoAuthorizationException.class, () -> access.check(user), access.name());
        }
    }

    static AppUser user(String... codes) {
        final Role role = new Role("role", "test role");
        for (String code : codes) {
            // the code is action_entity: ALL_FUNCTIONS is action ALL on FUNCTIONS
            final int split = code.indexOf('_');
            role.updatePermission(new Permission("test", code.substring(split + 1), code.substring(0, split)), true);
        }
        return new AppUser(null, new User("analyst", "password", List.of()), Set.of(role), "analyst@example.test", "Ana", "Lyst", null,
                false, false);
    }
}
