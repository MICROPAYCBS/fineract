/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.savings.service;

import static org.mockito.Mockito.mock;

import com.google.gson.JsonParser;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;

/**
 * Builds a service with a mock for each constructor parameter and hands the mocks out by type.
 */
final class ServiceMocks {

    private final Map<Class<?>, Object> mocks = new HashMap<>();

    <T> ServiceMocks use(final Class<T> type, final T instance) {
        this.mocks.put(type, instance);
        return this;
    }

    <T> T get(final Class<T> type) {
        final Object found = this.mocks.get(type);
        if (found == null) {
            throw new IllegalArgumentException("The service does not take a " + type.getSimpleName());
        }
        return type.cast(found);
    }

    <T> T build(final Class<T> service) {
        final Constructor<?> constructor = service.getConstructors()[0];
        final Object[] arguments = new Object[constructor.getParameterCount()];
        for (int i = 0; i < arguments.length; i++) {
            arguments[i] = this.mocks.computeIfAbsent(constructor.getParameterTypes()[i], type -> mock(type));
        }
        try {
            return service.cast(constructor.newInstance(arguments));
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A request with single quotes for double ones; {@code id} is the resource, {@code savingsId} the account. */
    static JsonCommand command(final String json, final Long id, final Long savingsId) {
        final String body = json.replace('\'', '"');
        return JsonCommand.from(body, JsonParser.parseString(body), new FromJsonHelper(), null, id, null, null, null, null, savingsId, null,
                null, null, null, null, null, null);
    }
}
