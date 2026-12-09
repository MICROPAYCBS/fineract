/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.hold.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class FraudHoldNotFoundException extends AbstractPlatformResourceNotFoundException {

    public FraudHoldNotFoundException(final Long id) {
        super("error.msg.fraud.hold.id.invalid", "Fraud hold with identifier " + id + " does not exist", id);
    }
}
