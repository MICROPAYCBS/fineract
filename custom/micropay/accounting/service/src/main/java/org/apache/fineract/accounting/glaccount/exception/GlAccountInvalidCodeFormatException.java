/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.accounting.glaccount.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

public class GlAccountInvalidCodeFormatException extends AbstractPlatformDomainRuleException {

    public GlAccountInvalidCodeFormatException(final String glCode, final int expectedLength) {
        super("error.msg.glaccount.glcode.invalid.format", "GL account code '" + glCode + "' must be exactly " + expectedLength
                + " numeric digits when structured GL codes are enforced", glCode, expectedLength);
    }
}
