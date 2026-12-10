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

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.useradministration.domain.AppUser;

/**
 * Who may call each fraud engine endpoint. ALL_FUNCTIONS always may. A read rule also accepts ALL_FUNCTIONS_READ (as
 * Fineract's validateHasReadPermission does); an explicit rule needs one of its permissions held by a role.
 */
public enum FraudEngineAccess {

    /** GET alerts, stats, watchlist sources. */
    READ_ALERTS(true, "READ_FRAUD_HOLD"),
    /** GET one alert: also the screens that link to an alert (holds, blacklist, FIA reports). */
    READ_ALERT(true, "READ_FRAUD_HOLD", "CREATE_FRAUD_HOLD", "CREATE_CLIENTBLACKLIST", "READ_FIAREPORT", "CREATE_FIAREPORT",
            "UPDATE_FIAREPORT", "MARKSUBMITTED_FIAREPORT"),
    /** PUT one alert (status, verdict, assignment, note). */
    UPDATE_ALERT(false, "READ_FRAUD_HOLD", "MARKSUBMITTED_FIAREPORT"),
    /** POST watchlist/refresh. */
    REFRESH_WATCHLIST(false, "READ_FRAUD_HOLD"),
    /** POST watchlist/check: also onboarding (customers, beneficial owners, blacklist). */
    CHECK_WATCHLIST(true, "READ_FRAUD_HOLD", "CREATE_CLIENT", "CREATE_CLIENTUBO", "UPDATE_CLIENTUBO", "CREATE_CLIENTBLACKLIST",
            "UPDATE_CLIENTBLACKLIST"),
    /** GET rules/status. */
    READ_RULES_STATUS(true, "READ_FRAUDRULESET"),
    /** POST rules/refresh: also whoever approves or cancels a rule version. */
    REFRESH_RULES(false, "READ_FRAUDRULESET", "APPROVE_FRAUDRULESET", "CANCEL_FRAUDRULESET");

    public static final String ALL_FUNCTIONS_READ = "ALL_FUNCTIONS_READ";

    private final ImmutableList<String> permissions;

    FraudEngineAccess(boolean readRule, String... codes) {
        final List<String> all = new ArrayList<>(List.of(codes));
        if (readRule) {
            all.add(ALL_FUNCTIONS_READ);
        }
        this.permissions = ImmutableList.copyOf(all);
    }

    /** The permissions that grant access, ALL_FUNCTIONS aside. */
    public List<String> permissions() {
        return permissions;
    }

    /**
     * @throws NoAuthorizationException
     *             when the user holds none of them (Fineract's usual 403)
     */
    public void check(AppUser user) {
        if (!user.hasAnyPermission(permissions)) {
            throw new NoAuthorizationException("User has no authority to: " + name());
        }
    }
}
