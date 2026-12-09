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

public class GlAccountCodeHeaderMismatchException extends AbstractPlatformDomainRuleException {

    public GlAccountCodeHeaderMismatchException(final String glCode, final String parentGlCode, final String headerStem) {
        super("error.msg.glaccount.glcode.header.mismatch", "GL account code '" + glCode + "' must start with '" + headerStem
                + "' under parent header '" + parentGlCode + "' when structured GL codes are enforced", glCode, parentGlCode, headerStem);
    }
}
