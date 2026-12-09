/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.interbranch.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class InterBranchGlRuleNotFoundException extends AbstractPlatformResourceNotFoundException {

    public InterBranchGlRuleNotFoundException(final Long ruleId) {
        super("error.msg.inter.branch.gl.rule.not.found", "Inter-branch GL rule with identifier `" + ruleId + "` does not exist", ruleId);
    }
}
