/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.interbranch.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.common.AccountingConstants.FinancialActivity;
import org.apache.fineract.accounting.financialactivityaccount.domain.FinancialActivityAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.infrastructure.interbranch.domain.InterBranchGlRule;
import org.apache.fineract.infrastructure.interbranch.domain.InterBranchGlRuleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InterBranchGlAccountReadServiceImpl implements InterBranchGlAccountReadService {

    private final InterBranchGlRuleRepository interBranchGlRuleRepository;
    private final FinancialActivityAccountRepositoryWrapper financialActivityAccountRepository;

    @Override
    public GLAccount resolveClearingAccount(final Long servicingOfficeId, final Long homeOfficeId, final String currencyCode) {
        final List<InterBranchGlRule> rules = this.interBranchGlRuleRepository.findActiveRulesForOffices(servicingOfficeId, homeOfficeId,
                currencyCode);
        if (!rules.isEmpty()) {
            return rules.get(0).getGlAccount();
        }
        return this.financialActivityAccountRepository
                .findByFinancialActivityTypeWithNotFoundDetection(FinancialActivity.INTER_BRANCH_RECON.getValue()).getGlAccount();
    }
}
