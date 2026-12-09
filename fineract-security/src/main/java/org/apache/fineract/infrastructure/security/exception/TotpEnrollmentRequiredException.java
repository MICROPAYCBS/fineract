/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.security.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

public class TotpEnrollmentRequiredException extends AbstractPlatformDomainRuleException {

    public TotpEnrollmentRequiredException() {
        super("error.msg.twofactor.totp.enrollment.required",
                "Authenticator (TOTP) enrollment is required before two-factor authentication can complete");
    }
}
