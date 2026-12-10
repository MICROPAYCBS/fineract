/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.exception;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exceptionmapper.FineractExceptionMapper;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Fineract's error JSON for {@link FraudEngineException}, with the exception's code as userMessageGlobalisationCode
 * (the upstream 503/404 mappers put a generic code there). Registered like the upstream mappers: a {@code @Provider}
 * bean, which JerseyConfig picks up.
 */
@Provider
@Component
@Scope("singleton")
public class FraudEngineExceptionMapper implements FineractExceptionMapper, ExceptionMapper<FraudEngineException> {

    @Override
    public Response toResponse(final FraudEngineException exception) {
        return Response.status(exception.getHttpStatus()).entity(body(exception)).type(MediaType.APPLICATION_JSON).build();
    }

    public static ApiGlobalErrorResponse body(FraudEngineException exception) {
        final String code = exception.getGlobalisationMessageCode();
        final String message = exception.getDefaultUserMessage();
        return ApiGlobalErrorResponse.create(exception.getHttpStatus(), code, message, message,
                List.of(ApiParameterError.generalError(code, message)));
    }

    @Override
    public int errorCode() {
        return 5030;
    }
}
