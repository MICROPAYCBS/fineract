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

public interface CashierAccessReadService {

    /**
     * True when the current user may list or view any cashier in their office hierarchy ({@code READ_TELLER}).
     */
    boolean canReadAllCashiersForCurrentUser();

    /**
     * True when the current user may view only the cashier linked to their staff record ({@code READ_MY_CASHIER}).
     */
    boolean canReadOwnCashierForCurrentUser();

    /**
     * Ensures the current user has at least one cashier/teller read permission.
     */
    void validateCanAccessTellerOrCashierRead();

    /**
     * Ensures the current user may read teller/cashier admin templates ({@code READ_TELLER} only).
     */
    void validateCanAccessCashierAdminRead();

    /**
     * Ensures the current user may read the cashier with the given staff assignment. Returns 404 when a self-read user
     * requests another staff member's cashier.
     */
    void validateCanReadCashier(Long cashierStaffId, Long cashierId);

    /**
     * When the user has only {@code READ_MY_CASHIER}, returns their staff id for SQL filtering; otherwise {@code null}.
     */
    Long selfReadStaffIdFilterOrNull();
}
