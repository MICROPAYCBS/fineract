/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.industry.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class IndustryNotFoundException extends AbstractPlatformResourceNotFoundException {

    public IndustryNotFoundException(final Long id) {
        super("error.msg.industry.id.invalid", "Industry with identifier `" + id + "` does not exist.", id);
    }
}
