/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.security.service;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

/** Too many wrong two-factor codes; see {@link MicropayOtpAttemptGuard}. */
public class OTPAttemptsExceededException extends AbstractPlatformDomainRuleException {

    public OTPAttemptsExceededException(final long lockMinutes) {
        super("error.msg.twofactor.otp.attempts.exceeded",
                "Too many wrong codes. Wait " + lockMinutes + " minutes, then sign in again to get a new code.", lockMinutes);
    }
}
