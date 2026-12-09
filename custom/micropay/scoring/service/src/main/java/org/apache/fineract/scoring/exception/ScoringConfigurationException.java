/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

/**
 * A scorecard or product configuration breaks a rule, for example an unknown characteristic, overlapping grade bands or
 * a datatable that is not registered.
 */
public class ScoringConfigurationException extends AbstractPlatformDomainRuleException {

    public ScoringConfigurationException(final String messageCodeSuffix, final String defaultUserMessage, final Object... userMessageArgs) {
        super("error.msg.scoring.configuration." + messageCodeSuffix, defaultUserMessage, userMessageArgs);
    }
}
