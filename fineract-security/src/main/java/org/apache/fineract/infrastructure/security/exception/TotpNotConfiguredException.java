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

public class TotpNotConfiguredException extends AbstractPlatformDomainRuleException {

    public TotpNotConfiguredException() {
        super("error.msg.twofactor.totp.not.configured", "Authenticator (TOTP) is not the configured two-factor delivery method");
    }
}
