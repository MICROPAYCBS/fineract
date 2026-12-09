/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.alert;

import java.io.Serial;

public class AlertNotFoundException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public AlertNotFoundException(Long id) {
        super("Alert " + id + " does not exist");
    }
}
