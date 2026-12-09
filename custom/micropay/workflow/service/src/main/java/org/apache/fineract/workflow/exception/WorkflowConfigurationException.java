/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

/**
 * Raised when a workflow definition's structure violates a configuration rule, e.g. circular transitions, unreachable
 * stages, missing actions or an invalid escalation target.
 */
public class WorkflowConfigurationException extends AbstractPlatformDomainRuleException {

    public WorkflowConfigurationException(final String messageCodeSuffix, final String defaultUserMessage,
            final Object... userMessageArgs) {
        super("error.msg.workflow.configuration." + messageCodeSuffix, defaultUserMessage, userMessageArgs);
    }
}
