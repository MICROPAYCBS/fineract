/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.filter;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Collection;

/** Fineract-style error bodies for the privacy filters. */
final class MaskedValueError {

    private MaskedValueError() {}

    /** 400: the request would save masked values. */
    static String json(Collection<String> fields) {
        final JsonObject body = new JsonObject();
        body.addProperty("developerMessage", "The request contains masked personal data (" + String.join(", ", fields)
                + "). Reveal the client's data and enter the full values.");
        body.addProperty("httpStatusCode", "400");
        body.addProperty("defaultUserMessage", "Masked values cannot be saved. Show the client's data first, then edit.");
        body.addProperty("userMessageGlobalisationCode", "error.msg.privacy.masked.value");
        final JsonArray errors = new JsonArray();
        for (String field : fields) {
            final JsonObject error = new JsonObject();
            error.addProperty("developerMessage", "The value of `" + field + "` is masked.");
            error.addProperty("defaultUserMessage", "The value of `" + field + "` is masked.");
            error.addProperty("userMessageGlobalisationCode", "error.msg.privacy.masked.value");
            error.addProperty("parameterName", field);
            errors.add(error);
        }
        body.add("errors", errors);
        return body.toString();
    }

    /** 403: a photo or document file withheld from a user who may not see the client's data. */
    static String hidden() {
        final JsonObject body = new JsonObject();
        body.addProperty("developerMessage",
                "The client's personal data is hidden. It needs READ_CLIENTPII or a reveal (REVEAL_CLIENTPII).");
        body.addProperty("httpStatusCode", "403");
        body.addProperty("defaultUserMessage", "Hidden for privacy. Show the client's data to see it.");
        body.addProperty("userMessageGlobalisationCode", "error.msg.privacy.pii.hidden");
        body.add("errors", new JsonArray());
        return body.toString();
    }
}
