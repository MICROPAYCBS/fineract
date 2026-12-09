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

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class ScoringAuthorityRuleNotFoundException extends AbstractPlatformResourceNotFoundException {

    public ScoringAuthorityRuleNotFoundException(final Long id) {
        super("error.msg.scoring.authority.rule.not.found", "Authority rule with identifier " + id + " does not exist", id);
    }
}
