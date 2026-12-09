/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.customerclass.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class CustomerClassNotFoundException extends AbstractPlatformResourceNotFoundException {

    public CustomerClassNotFoundException(final Long id) {
        super("error.msg.customer.class.not.found", "Customer class with identifier " + id + " does not exist.", id);
    }
}
