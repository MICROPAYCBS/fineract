/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.platform.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationPropertyData;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationProperty;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.junit.jupiter.api.Test;

class MicropayConfigurationServiceSessionIdleTest {

    @Test
    void disabledIdleTimeoutReturnsZero() {
        assertEquals(0, service(false, 15L).retrieveSessionIdleTimeoutMinutes());
    }

    @Test
    void enabledIdleTimeoutReturnsTheStoredValue() {
        assertEquals(20, service(true, 20L).retrieveSessionIdleTimeoutMinutes());
    }

    @Test
    void enabledIdleTimeoutWithNoValueReturnsFifteen() {
        assertEquals(15, service(true, null).retrieveSessionIdleTimeoutMinutes());
    }

    @Test
    void disabledWarningReturnsZero() {
        assertEquals(0, warning(false, 60L).retrieveSessionIdleWarningSeconds());
    }

    @Test
    void enabledWarningReturnsTheStoredValue() {
        assertEquals(30, warning(true, 30L).retrieveSessionIdleWarningSeconds());
    }

    @Test
    void enabledWarningWithNoValueReturnsSixty() {
        assertEquals(60, warning(true, null).retrieveSessionIdleWarningSeconds());
    }

    private static MicropayConfigurationServiceImpl service(final boolean enabled, final Long value) {
        return domain(MicropayGlobalConfigurationConstants.SESSION_IDLE_TIMEOUT_MINUTES, enabled, value);
    }

    private static MicropayConfigurationServiceImpl warning(final boolean enabled, final Long value) {
        return domain(MicropayGlobalConfigurationConstants.SESSION_IDLE_WARNING_SECONDS, enabled, value);
    }

    private static MicropayConfigurationServiceImpl domain(final String name, final boolean enabled, final Long value) {
        final GlobalConfigurationRepositoryWrapper repository = mock(GlobalConfigurationRepositoryWrapper.class);
        final GlobalConfigurationProperty property = mock(GlobalConfigurationProperty.class);
        when(repository.findOneByNameWithNotFoundDetection(name)).thenReturn(property);
        when(property.toData()).thenReturn(new GlobalConfigurationPropertyData().setEnabled(enabled).setValue(value));
        return new MicropayConfigurationServiceImpl(repository);
    }
}
