/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

/**
 * A treasury account breaks a rule, for example a GL account that is not an asset detail account, a currency the
 * organisation does not use or a change to a closed account.
 */
public class TreasuryAccountException extends AbstractPlatformDomainRuleException {

    public TreasuryAccountException(final String messageCodeSuffix, final String defaultUserMessage, final Object... userMessageArgs) {
        super("error.msg.treasury.account." + messageCodeSuffix, defaultUserMessage, userMessageArgs);
    }
}
