/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ruleset.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class FraudRuleSetNotFoundException extends AbstractPlatformResourceNotFoundException {

    public FraudRuleSetNotFoundException(final Long id) {
        super("error.msg.fraud.rule.set.id.invalid", "Fraud rule set " + id + " does not exist", id);
    }
}
