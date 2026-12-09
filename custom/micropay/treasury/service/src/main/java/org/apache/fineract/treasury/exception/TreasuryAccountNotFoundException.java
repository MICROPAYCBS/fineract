/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class TreasuryAccountNotFoundException extends AbstractPlatformResourceNotFoundException {

    public TreasuryAccountNotFoundException(final Long id) {
        super("error.msg.treasury.account.not.found", "Treasury account with identifier " + id + " does not exist", id);
    }
}
