/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.portfolio.savings.service.SavingsAccountWritePlatformService;
import org.mockito.stubbing.Answer;

/**
 * Savings accounts whose blocks behave as Fineract's: debits and credits are blocked one by one or together, only an
 * active account can be changed, and the reason has to fit its column.
 */
public final class SavingsBlocks {

    public static final int NONE = 0;
    public static final int BLOCK = 400;
    public static final int BLOCK_CREDIT = 500;
    public static final int BLOCK_DEBIT = 600;
    private static final int REASON_LENGTH = 256;

    private SavingsBlocks() {}

    public static SavingsAccountWritePlatformService on(FraudDatabase db) {
        final SavingsAccountWritePlatformService savings = mock(SavingsAccountWritePlatformService.class);
        lenient().when(savings.blockDebits(anyLong(), any())).thenAnswer(change(db, BLOCK_CREDIT, BLOCK_DEBIT));
        lenient().when(savings.blockCredits(anyLong(), any())).thenAnswer(change(db, BLOCK_DEBIT, BLOCK_CREDIT));
        lenient().when(savings.unblockDebits(anyLong())).thenAnswer(change(db, BLOCK, BLOCK_CREDIT, NONE));
        lenient().when(savings.unblockCredits(anyLong())).thenAnswer(change(db, BLOCK, BLOCK_DEBIT, NONE));
        return savings;
    }

    public static int of(FraudDatabase db, Long savingsId) {
        return db.jdbc().queryForObject("SELECT sub_status_enum FROM m_savings_account WHERE id = ?", Integer.class, savingsId);
    }

    /** Blocking: both when the other side is blocked already. */
    private static Answer<Object> change(FraudDatabase db, int other, int alone) {
        return change(db, other, BLOCK, alone);
    }

    private static Answer<Object> change(FraudDatabase db, int when, int then, int otherwise) {
        return call -> {
            final Long id = call.getArgument(0);
            final Integer status = db.jdbc().queryForObject("SELECT status_enum FROM m_savings_account WHERE id = ?", Integer.class, id);
            if (status != 300) {
                throw new GeneralPlatformDomainRuleException("validation.msg.savingsaccount.not.active", "Not active");
            }
            if (call.getArguments().length > 1
                    && call.<JsonCommand>getArgument(1).stringValueOfParameterNamed("reasonForBlock").length() > REASON_LENGTH) {
                throw new IllegalStateException("value too long for reason_for_block");
            }
            db.set("m_savings_account", id, "sub_status_enum", of(db, id) == when ? then : otherwise);
            return null;
        };
    }
}
