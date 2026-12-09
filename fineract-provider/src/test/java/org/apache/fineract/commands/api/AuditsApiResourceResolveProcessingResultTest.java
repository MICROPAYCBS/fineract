/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.commands.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.junit.jupiter.api.Test;

class AuditsApiResourceResolveProcessingResultTest {

    @Test
    void acceptsNumberNameAndDisplayText() {
        assertEquals(1, AuditsApiResource.resolveProcessingResult("status", "1"));
        assertEquals(0, AuditsApiResource.resolveProcessingResult("status", "0"));
        assertEquals(1, AuditsApiResource.resolveProcessingResult("processingResult", "Processed"));
        assertEquals(2, AuditsApiResource.resolveProcessingResult("processingResult", "awaiting approval"));
        assertEquals(4, AuditsApiResource.resolveProcessingResult("status", "UNDER_PROCESSING"));
        assertNull(AuditsApiResource.resolveProcessingResult("status", "  "));
        assertNull(AuditsApiResource.resolveProcessingResult("status", null));
    }

    @Test
    void rejectsUnknownValues() {
        final PlatformApiDataValidationException numeric = assertThrows(PlatformApiDataValidationException.class,
                () -> AuditsApiResource.resolveProcessingResult("status", "9"));
        assertEquals("validation.msg.audit.status.is.not.one.of.expected.enumerations",
                numeric.getErrors().get(0).getUserMessageGlobalisationCode());

        final PlatformApiDataValidationException named = assertThrows(PlatformApiDataValidationException.class,
                () -> AuditsApiResource.resolveProcessingResult("processingResult", "Done"));
        assertEquals("validation.msg.audit.processingResult.is.not.one.of.expected.enumerations",
                named.getErrors().get(0).getUserMessageGlobalisationCode());
    }
}
