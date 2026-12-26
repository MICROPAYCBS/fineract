/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.refdata;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import org.apache.fineract.infrastructure.core.serialization.ToApiJsonSerializer;

/**
 * The body of an update, with the names that were sent as null. A request object alone cannot tell a null from a value
 * that was left out, so an optional value could never be cleared.
 */
@JsonDeserialize(using = UpdateBody.Reader.class)
public record UpdateBody<T>(T request, Set<String> nulls) {

    /** The request without its nulls, except for the values that may be cleared. */
    public String toJson(final ToApiJsonSerializer<T> serializer, final Set<String> clearable) {
        final String json = serializer.serialize(this.request);
        final Set<String> cleared = new HashSet<>(this.nulls);
        cleared.retainAll(clearable);
        if (cleared.isEmpty()) {
            return json;
        }
        final JsonObject object = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
        cleared.forEach(name -> object.add(name, JsonNull.INSTANCE));
        return object.toString();
    }

    static final class Reader extends JsonDeserializer<UpdateBody<?>> implements ContextualDeserializer {

        private final JavaType requestType;

        Reader() {
            this(null);
        }

        private Reader(final JavaType requestType) {
            this.requestType = requestType;
        }

        @Override
        public JsonDeserializer<?> createContextual(final DeserializationContext context, final BeanProperty property) {
            return new Reader(context.getContextualType().containedType(0));
        }

        @Override
        public UpdateBody<?> deserialize(final JsonParser parser, final DeserializationContext context) throws IOException {
            final JsonNode body = context.readTree(parser);
            final Set<String> nulls = new HashSet<>();
            body.fields().forEachRemaining(field -> {
                if (field.getValue().isNull()) {
                    nulls.add(field.getKey());
                }
            });
            return new UpdateBody<>(context.readTreeAsValue(body, this.requestType), nulls);
        }

        @Override
        public UpdateBody<?> getNullValue(final DeserializationContext context) {
            return new UpdateBody<>(null, Set.of());
        }
    }
}
