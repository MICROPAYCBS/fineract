/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

/** What every API class of the module is made with, for tests of those classes. */
public final class FraudApi {

    private final AppUser user = mock(AppUser.class);
    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);

    public FraudApi() {
        when(context.authenticatedUser()).thenReturn(user);
    }

    public AppUser user() {
        return user;
    }

    public PlatformSecurityContext context() {
        return context;
    }

    public PortfolioCommandSourceWritePlatformService commands() {
        return commands;
    }

    @SuppressWarnings("unchecked")
    public <T> DefaultToApiJsonSerializer<T> serializer() {
        return mock(DefaultToApiJsonSerializer.class);
    }

    /** The signed-in user may read nothing. */
    public void mayNotRead() {
        doThrow(new NoAuthorizationException("no")).when(user).validateHasReadPermission(anyString());
    }

    /** The commands sent so far, of which there must be this many. */
    public List<CommandWrapper> sent(int count) {
        final ArgumentCaptor<CommandWrapper> sent = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(commands, Mockito.times(count)).logCommandSource(sent.capture());
        return sent.getAllValues();
    }
}
