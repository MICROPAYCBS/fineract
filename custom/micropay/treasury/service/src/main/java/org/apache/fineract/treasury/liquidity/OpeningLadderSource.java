/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.liquidity;

import static org.apache.fineract.treasury.api.TreasuryApiConstants.MODULE_ENABLED_PROPERTY;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.treasury.domain.TreasuryAccount;
import org.apache.fineract.treasury.domain.TreasuryAccountRepository;
import org.apache.fineract.treasury.domain.TreasuryAccountStatus;
import org.apache.fineract.treasury.domain.TreasuryAccountType;
import org.apache.fineract.treasury.service.TreasuryBalanceReader;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * The opening stock of liquid treasury accounts (bank, central bank, mobile wallet and vault; not agent float pools):
 * each active account's GL balance on the as-of date, in the first bucket. Their total is exactly the GL balance of the
 * accounts included.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class OpeningLadderSource implements LadderSource {

    static final Set<TreasuryAccountType> LIQUID = EnumSet.of(TreasuryAccountType.BANK, TreasuryAccountType.CENTRAL_BANK,
            TreasuryAccountType.MOBILE_WALLET, TreasuryAccountType.VAULT);

    private final TreasuryAccountRepository accountRepository;
    private final TreasuryBalanceReader balanceReader;

    @Override
    public LadderSourceCode code() {
        return LadderSourceCode.OPENING;
    }

    @Override
    public List<LadderFlow> flows(final LadderContext context) {
        final List<TreasuryAccount> accounts = this.accountRepository.findByStatusOrderByIdAsc(TreasuryAccountStatus.ACTIVE).stream()
                .filter(a -> LIQUID.contains(a.getAccountType()) && a.getCurrencyCode().equals(context.currencyCode())
                        && (context.officeId() == null || context.officeId().equals(a.getOfficeId())))
                .toList();
        final Map<Long, BigDecimal> balances = this.balanceReader.glBalances(accounts.stream().map(TreasuryAccount::getId).toList(),
                context.asOf());
        final List<LadderFlow> flows = new ArrayList<>();
        for (final TreasuryAccount account : accounts) {
            flows.add(LadderFlow.contractual(LadderSourceCode.OPENING, account.getAccountType().name(), account.getId(), account.getCode(),
                    null, balances.getOrDefault(account.getId(), BigDecimal.ZERO)));
        }
        return flows;
    }
}
