/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class IdentityTypeNotFoundException extends AbstractPlatformResourceNotFoundException {

    public IdentityTypeNotFoundException(final Long id) {
        super("error.msg.identity.type.not.found", "Identity type with identifier `" + id + "` does not exist.", id);
    }
}
