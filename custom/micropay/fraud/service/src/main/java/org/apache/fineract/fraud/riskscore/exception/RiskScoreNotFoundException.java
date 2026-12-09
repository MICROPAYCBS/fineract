/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.riskscore.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class RiskScoreNotFoundException extends AbstractPlatformResourceNotFoundException {

    public RiskScoreNotFoundException(final String what, final Long id) {
        super("error.msg." + what.replace(' ', '.') + ".id.invalid", capitalize(what) + " " + id + " does not exist", id);
    }

    private static String capitalize(String what) {
        return what.isEmpty() ? what : Character.toUpperCase(what.charAt(0)) + what.substring(1);
    }
}
