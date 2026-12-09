/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.teller.service;

import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.teller.api.TellerCashierAccessConstants;
import org.apache.fineract.organisation.teller.exception.CashierNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CashierAccessReadServiceImpl implements CashierAccessReadService {

    private static final String INSUFFICIENT_CASHIER_READ = "Insufficient permission to read cashier data.";
    private static final String INSUFFICIENT_TELLER_READ = "Insufficient permission to read teller data.";

    private final PlatformSecurityContext context;

    @Override
    public boolean canReadAllCashiersForCurrentUser() {
        final AppUser user = this.context.authenticatedUser();
        return !user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "ALL_FUNCTIONS_READ", TellerCashierAccessConstants.READ_TELLER_PERMISSION);
    }

    @Override
    public boolean canReadOwnCashierForCurrentUser() {
        return this.context.authenticatedUser().hasSpecificPermissionTo(TellerCashierAccessConstants.READ_MY_CASHIER_PERMISSION);
    }

    @Override
    public void validateCanAccessTellerOrCashierRead() {
        if (canReadAllCashiersForCurrentUser() || canReadOwnCashierForCurrentUser()) {
            return;
        }
        throw new NoAuthorizationException(INSUFFICIENT_TELLER_READ);
    }

    @Override
    public void validateCanAccessCashierAdminRead() {
        if (canReadAllCashiersForCurrentUser()) {
            return;
        }
        throw new NoAuthorizationException(INSUFFICIENT_CASHIER_READ);
    }

    @Override
    public void validateCanReadCashier(final Long cashierStaffId, final Long cashierId) {
        validateCanAccessTellerOrCashierRead();
        if (canReadAllCashiersForCurrentUser()) {
            return;
        }
        final Long userStaffId = this.context.authenticatedUser().getStaffId();
        if (userStaffId == null || !userStaffId.equals(cashierStaffId)) {
            throw new CashierNotFoundException(cashierId);
        }
    }

    @Override
    public Long selfReadStaffIdFilterOrNull() {
        if (canReadAllCashiersForCurrentUser()) {
            return null;
        }
        if (canReadOwnCashierForCurrentUser()) {
            return this.context.authenticatedUser().getStaffId();
        }
        return null;
    }
}
