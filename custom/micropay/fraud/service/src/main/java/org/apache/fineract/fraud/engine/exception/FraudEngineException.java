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

import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.ERROR_BAD_REQUEST;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.ERROR_FAILED;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.ERROR_NOT_FOUND;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.ERROR_REJECTED;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.ERROR_UNCONFIGURED;
import static org.apache.fineract.fraud.engine.service.FraudEngineConstants.ERROR_UNREACHABLE;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformException;

/**
 * A call to the fraud engine through Fineract that did not succeed. Mapped by {@link FraudEngineExceptionMapper} to its
 * HTTP status with its code as the top-level userMessageGlobalisationCode. The messages never carry the engine's
 * address, key or response body.
 */
public class FraudEngineException extends AbstractPlatformException {

    private static final long serialVersionUID = 1L;

    private final int httpStatus;

    public FraudEngineException(int httpStatus, String globalisationMessageCode, String defaultUserMessage) {
        super(globalisationMessageCode, defaultUserMessage);
        this.httpStatus = httpStatus;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public static FraudEngineException unconfigured() {
        return new FraudEngineException(503, ERROR_UNCONFIGURED, "The fraud engine connection is not set up.");
    }

    public static FraudEngineException unreachable() {
        return new FraudEngineException(503, ERROR_UNREACHABLE, "The fraud engine could not be reached. Try again shortly.");
    }

    public static FraudEngineException rejected() {
        return new FraudEngineException(503, ERROR_REJECTED, "The fraud engine refused the connection key.");
    }

    public static FraudEngineException notFound() {
        return new FraudEngineException(404, ERROR_NOT_FOUND, "Not found in the fraud engine.");
    }

    public static FraudEngineException badRequest() {
        return new FraudEngineException(400, ERROR_BAD_REQUEST, "The fraud engine did not accept the request.");
    }

    public static FraudEngineException failed() {
        return new FraudEngineException(502, ERROR_FAILED, "The fraud engine could not complete the request.");
    }
}
