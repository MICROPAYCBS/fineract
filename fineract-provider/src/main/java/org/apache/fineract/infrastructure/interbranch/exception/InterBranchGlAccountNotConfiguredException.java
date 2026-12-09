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

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

public class InterBranchGlAccountNotConfiguredException extends AbstractPlatformDomainRuleException {

    public InterBranchGlAccountNotConfiguredException(final Long servicingOfficeId, final Long homeOfficeId) {
        super("error.msg.inter.branch.gl.account.not.configured",
                "No active inter-branch GL rule exists for servicing office " + servicingOfficeId + " and book office " + homeOfficeId,
                servicingOfficeId, homeOfficeId);
    }
}
