/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.data;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JobDetailDataValidatorDescriptionTest {

    private JobDetailDataValidator validator;

    @BeforeEach
    void setUp() {
        validator = new JobDetailDataValidator(new FromJsonHelper());
    }

    @Test
    void acceptsDescriptionOnlyUpdate() {
        assertDoesNotThrow(() -> validator.validateForUpdate("{\"description\":\"Rebuilds daily GL balance snapshots.\"}"));
    }

    @Test
    void acceptsEmptyDescriptionToClear() {
        assertDoesNotThrow(() -> validator.validateForUpdate("{\"description\":\"\"}"));
    }

    @Test
    void rejectsDescriptionLongerThan500() {
        final String tooLong = "x".repeat(501);
        final PlatformApiDataValidationException ex = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForUpdate("{\"description\":\"" + tooLong + "\"}"));
        assertTrue(ex.getErrors().stream().anyMatch(error -> error.getUserMessageGlobalisationCode().contains("exceeds.max.length")));
    }

    @Test
    void acceptsDescriptionAtMaxLength() {
        assertDoesNotThrow(() -> validator.validateForUpdate("{\"description\":\"" + "x".repeat(500) + "\"}"));
    }
}
