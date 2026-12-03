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
package org.apache.fineract.fraud.blacklist.listener;

import static org.apache.fineract.fraud.hold.service.FraudHoldConstants.MODULE_ENABLED_PROPERTY;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.fraud.blacklist.data.BlacklistFlag;
import org.apache.fineract.fraud.blacklist.service.BlacklistMaintenanceService;
import org.apache.fineract.fraud.blacklist.service.BlacklistRepository;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.savings.SavingsActivateBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.savings.SavingsCreateBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.share.ShareAccountCreateBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Enforces blacklist entries on account applications through business events, with no change to core services. Internal
 * listeners run inside the submitting transaction, so throwing refuses the application and nothing is saved.
 * <ul>
 * <li>Savings and share applications are refused while an entry in force blocks account opening.</li>
 * <li>Loan applications (individual and group members) are refused while an entry in force blocks loan
 * applications.</li>
 * <li>When a savings account is activated, the money blocks of the owner's entries in force are placed on it.</li>
 * </ul>
 * Group-only accounts have no client and are not checked.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class BlacklistAccountListeners {

    private final BusinessEventNotifierService businessEventNotifierService;
    private final BlacklistRepository repository;
    private final BlacklistMaintenanceService maintenanceService;

    @PostConstruct
    public void addListeners() {
        businessEventNotifierService.addPostBusinessEventListener(SavingsCreateBusinessEvent.class,
                event -> refuseIfBlocked(event.get().clientId(), BlacklistFlag.BLOCK_ACCOUNT_OPENING, "savings account"));
        businessEventNotifierService.addPostBusinessEventListener(ShareAccountCreateBusinessEvent.class,
                event -> refuseIfBlocked(event.get().getClientId(), BlacklistFlag.BLOCK_ACCOUNT_OPENING, "share account"));
        businessEventNotifierService.addPostBusinessEventListener(LoanCreatedBusinessEvent.class,
                event -> refuseIfBlocked(event.get().getClientId(), BlacklistFlag.BLOCK_LOAN_APPLICATION, "loan"));
        businessEventNotifierService.addPostBusinessEventListener(SavingsActivateBusinessEvent.class, event -> {
            final Long clientId = event.get().clientId();
            if (clientId != null) {
                maintenanceService.syncClient(clientId);
            }
        });
    }

    void refuseIfBlocked(Long clientId, BlacklistFlag flag, String product) {
        if (clientId == null || !repository.hasInForceEntryWith(clientId, flag, DateUtils.getBusinessLocalDate())) {
            return;
        }
        final String code = flag == BlacklistFlag.BLOCK_LOAN_APPLICATION ? "error.msg.client.blacklisted.loan.application"
                : "error.msg.client.blacklisted.account.opening";
        throw new GeneralPlatformDomainRuleException(code,
                "Client " + clientId + " is blacklisted: a new " + product + " cannot be opened while the blacklist entry is in force",
                clientId);
    }
}
