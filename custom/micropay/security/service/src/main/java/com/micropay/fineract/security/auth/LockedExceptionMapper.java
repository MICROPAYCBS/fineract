/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.security.auth;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.LockedException;
import org.springframework.stereotype.Component;

/**
 * Answers a sign-in to a locked user ({@code POST /authentication}) with the same 401 as a wrong password. Upstream has
 * no mapper for {@link LockedException}, so it became a 500. Giving the same answer as a wrong password also keeps the
 * response from telling a caller that an account exists and is locked; HTTP Basic already answers 401.
 */
@Provider
@Component
public class LockedExceptionMapper implements ExceptionMapper<LockedException> {

    private static final Logger LOG = LoggerFactory.getLogger(LockedExceptionMapper.class);

    @Override
    public Response toResponse(@SuppressWarnings("unused") final LockedException exception) {
        LOG.info("Sign-in refused: user is locked");
        return Response.status(Status.UNAUTHORIZED).entity(ApiGlobalErrorResponse.unAuthenticated()).type(MediaType.APPLICATION_JSON)
                .build();
    }
}
