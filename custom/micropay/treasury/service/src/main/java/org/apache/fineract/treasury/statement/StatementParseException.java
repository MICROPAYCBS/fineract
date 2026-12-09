/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.statement;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

/**
 * A statement file that cannot be read or does not add up. The message names the line where it can.
 */
public class StatementParseException extends AbstractPlatformDomainRuleException {

    public StatementParseException(final String messageCodeSuffix, final String defaultUserMessage, final Object... userMessageArgs) {
        super("error.msg.treasury.statement." + messageCodeSuffix, defaultUserMessage, userMessageArgs);
    }

    /**
     * @param cause
     *            the parsing error, if any; kept as the exception's cause
     */
    public static StatementParseException atLine(final int lineNumber, final String messageCodeSuffix, final String problem,
            final Throwable... cause) {
        final Object[] args = cause.length == 0 ? new Object[] { lineNumber } : new Object[] { lineNumber, cause[0] };
        return new StatementParseException(messageCodeSuffix, "Line " + lineNumber + ": " + problem, args);
    }
}
