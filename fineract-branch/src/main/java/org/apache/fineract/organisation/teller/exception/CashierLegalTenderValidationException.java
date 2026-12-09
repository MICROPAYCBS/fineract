/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.teller.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

@SuppressWarnings("serial")
public class CashierLegalTenderValidationException extends AbstractPlatformDomainRuleException {

    public CashierLegalTenderValidationException(final String globalisationMessageCode, final String defaultUserMessage) {
        super(globalisationMessageCode, defaultUserMessage);
    }
}
