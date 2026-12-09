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

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

public class UserSessionNotFoundException extends AbstractPlatformResourceNotFoundException {

    public UserSessionNotFoundException(final Long userId, final Long sessionId) {
        super("error.msg.usersession.not.found", "Active session with identifier " + sessionId + " does not exist for user " + userId,
                sessionId, userId);
    }
}
