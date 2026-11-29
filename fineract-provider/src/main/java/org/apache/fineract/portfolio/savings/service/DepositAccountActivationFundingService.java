/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
