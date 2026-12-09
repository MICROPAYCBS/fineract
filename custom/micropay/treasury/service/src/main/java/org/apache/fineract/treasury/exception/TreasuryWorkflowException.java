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
 * A transfer, agent float or float request breaks a rule: a step out of order, the same user taking two steps in a row,
 * a missing setting, or a posting that cannot be made.
 */
public class TreasuryWorkflowException extends AbstractPlatformDomainRuleException {

    public TreasuryWorkflowException(final String entity, final String messageCodeSuffix, final String defaultUserMessage,
            final Object... userMessageArgs) {
        super("error.msg.treasury." + entity + "." + messageCodeSuffix, defaultUserMessage, userMessageArgs);
    }
}
