/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.command;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.junit.jupiter.api.Test;

class ClientIdentifierCommandTest {

    @Test
    void createRequiresActiveOrInactiveStatus() {
        final PlatformApiDataValidationException missing = assertThrows(PlatformApiDataValidationException.class,
                () -> command(1L, "CM123456", null, null).validateForCreate());
        assertEquals("validation.msg.clientIdentifier.status.cannot.be.blank",
                missing.getErrors().get(0).getUserMessageGlobalisationCode());

        final PlatformApiDataValidationException empty = assertThrows(PlatformApiDataValidationException.class,
                () -> command(1L, "CM123456", "", null).validateForCreate());
        assertEquals("validation.msg.clientIdentifier.status.cannot.be.blank", empty.getErrors().get(0).getUserMessageGlobalisationCode());

        final PlatformApiDataValidationException unknown = assertThrows(PlatformApiDataValidationException.class,
                () -> command(1L, "CM123456", "Valid", null).validateForCreate());
        assertEquals("validation.msg.clientIdentifier.status.is.not.one.of.expected.enumerations",
                unknown.getErrors().get(0).getUserMessageGlobalisationCode());

        assertDoesNotThrow(() -> command(1L, "CM123456", "Active", null).validateForCreate());
        assertDoesNotThrow(() -> command(1L, "CM123456", "ACTIVE", null).validateForCreate());
        assertDoesNotThrow(() -> command(1L, "CM123456", "inactive", null).validateForCreate());
    }

    @Test
    void updateAllowsStatusOnly() {
        assertDoesNotThrow(() -> command(null, null, "Inactive", null).validateForUpdate());
    }

    private static ClientIdentifierCommand command(final Long documentTypeId, final String documentKey, final String status,
            final String description) {
        return new ClientIdentifierCommand(documentTypeId, documentKey, status, description, null, null, false, false);
    }
}
