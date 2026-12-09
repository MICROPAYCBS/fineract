/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.service;

import java.time.format.DateTimeFormatter;
import java.util.Set;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;

/**
 * Seam for how the opening deposit of a fixed or recurring deposit account is posted on activation.
 *
 * <p>
 * The default implementation does nothing, so activation keeps the standard behaviour: a transfer from the linked
 * savings account when there is one, otherwise a deposit with no payment detail.
 */
public interface DepositAccountActivationFundingService {

    /**
     * Extra request parameters the activate command accepts besides {@code activatedOnDate}, {@code locale} and
     * {@code dateFormat}.
     */
    default Set<String> supportedActivationParameters() {
        return Set.of();
    }

    /**
     * Posts the opening deposit of a just-activated term deposit account.
     *
     * @param account
     *            the fixed or recurring deposit account, already activated
     * @param amount
     *            the amount to deposit (greater than zero)
     * @param command
     *            the activate command
     * @param fmt
     *            the formatter for the command's dates
     * @return {@code true} when the deposit was posted here; {@code false} to let the caller use the standard funding
     */
    default boolean fundActivation(SavingsAccount account, Money amount, JsonCommand command, DateTimeFormatter fmt) {
        return false;
    }
}
