/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.accountnumberformat.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

public class AccountNumberSequenceExhaustedException extends AbstractPlatformDomainRuleException {

    public AccountNumberSequenceExhaustedException(final String scopeKey, final int width) {
        super("error.msg.account.number.sequence.exhausted", "Account number counter `" + scopeKey + "` has used every " + width
                + "-digit value. Widen the sequence segment in the account number preference.", scopeKey, width);
    }
}
