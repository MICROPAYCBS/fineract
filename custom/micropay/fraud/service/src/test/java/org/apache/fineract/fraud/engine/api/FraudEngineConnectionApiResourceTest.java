/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.Gson;
import java.util.Set;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection.Source;
import org.apache.fineract.fraud.engine.data.FraudEngineConnectionData;
import org.apache.fineract.fraud.engine.service.FraudEngineConnectionService;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class FraudEngineConnectionApiResourceTest {

    private static final String KEY = "very-secret-engine-key";

    @SuppressWarnings("unchecked")
    private final DefaultToApiJsonSerializer<Object> serializer = mock(DefaultToApiJsonSerializer.class);
    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final FraudEngineConnectionService connections = mock(FraudEngineConnectionService.class);
    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private final FraudEngineConnectionApiResource resource = new FraudEngineConnectionApiResource(context, connections, serializer,
            commands);

    @Test
    void readingTheConnectionNeverReturnsTheKey() {
        final AppUser user = mock(AppUser.class);
        when(context.authenticatedUser()).thenReturn(user);
        when(connections.current()).thenReturn(new FraudEngineConnection("https://fraud.example:8090", KEY, Source.SETTING));
        when(serializer.serialize(any())).thenAnswer(invocation -> new Gson().toJson(invocation.<Object>getArgument(0)));

        final String json = resource.get();

        verify(user).validateHasReadPermission("FRAUDENGINE");
        assertFalse(json.contains(KEY));
        final FraudEngineConnectionData data = new Gson().fromJson(json, FraudEngineConnectionData.class);
        assertEquals(new FraudEngineConnectionData("https://fraud.example:8090", true, true, "SETTING"), data);
    }

    @Test
    void theUpdateCommandMasksTheKeyInTheAuditTrail() {
        resource.update("{\"apiKey\":\"" + KEY + "\"}");
        final ArgumentCaptor<CommandWrapper> wrapper = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(commands).logCommandSource(wrapper.capture());
        assertEquals(Set.of("apiKey"), wrapper.getValue().getSanitizeJsonKeys());
        assertEquals("UPDATE_FRAUDENGINE", wrapper.getValue().getTaskPermissionName());
        assertEquals("FRAUDENGINE", wrapper.getValue().getEntityName());
        assertEquals("UPDATE", wrapper.getValue().getActionName());
    }
}
