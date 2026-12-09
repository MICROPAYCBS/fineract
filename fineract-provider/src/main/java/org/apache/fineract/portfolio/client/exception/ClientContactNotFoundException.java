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
import org.springframework.dao.EmptyResultDataAccessException;

public class ClientContactNotFoundException extends AbstractPlatformResourceNotFoundException {

    public ClientContactNotFoundException(final Long id) {
        super("error.msg.client.contact.not.found", "Client contact with identifier `" + id + "` does not exist.", id);
    }

    public ClientContactNotFoundException(final Long id, final EmptyResultDataAccessException e) {
        super("error.msg.client.contact.not.found", "Client contact with identifier `" + id + "` does not exist.", id, e);
    }
}
