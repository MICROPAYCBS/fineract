/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FraudEngineConnectionValidatorTest {

    private final FraudEngineConnectionValidator validator = new FraudEngineConnectionValidator(new FromJsonHelper());

    @Test
    void aValidAddressLosesItsTrailingSlashes() {
        final var update = validator.validate("{\"baseUrl\":\"  https://fraud.example:8090/engine//  \"}");
        assertEquals("https://fraud.example:8090/engine", update.baseUrl());
        assertNull(update.apiKey(), "a key not sent is kept");
    }

    @Test
    void anEmptyAddressOrKeyClearsIt() {
        final var update = validator.validate("{\"baseUrl\":\"\",\"apiKey\":\"\"}");
        assertEquals("", update.baseUrl());
        assertEquals("", update.apiKey());
    }

    @Test
    void theKeyIsTrimmed() {
        assertEquals("s3cret", validator.validate("{\"apiKey\":\"  s3cret \"}").apiKey());
    }

    @ParameterizedTest
    @ValueSource(strings = { "fraud.example:8090", "ftp://fraud.example", "https://user:pw@fraud.example", "https://fraud.example?x=1",
            "https://fraud.example#top", "http://", "not a url", "/api/v1" })
    void anAddressMustBeAPlainHttpUrl(String url) {
        assertEquals(List.of("validation.msg.fraudengine.baseUrl.invalid"),
                codes(() -> validator.validate("{\"baseUrl\":\"" + url + "\"}")));
    }

    @Test
    void anAddressOrKeyOver500CharactersIsTooLong() {
        final String longUrl = "https://fraud.example/" + "a".repeat(500);
        assertEquals(List.of("validation.msg.fraudengine.baseUrl.too.long"),
                codes(() -> validator.validate("{\"baseUrl\":\"" + longUrl + "\"}")));
        assertEquals(List.of("validation.msg.fraudengine.apiKey.too.long"),
                codes(() -> validator.validate("{\"apiKey\":\"" + "k".repeat(501) + "\"}")));
        assertEquals("k".repeat(500), validator.validate("{\"apiKey\":\"" + "k".repeat(500) + "\"}").apiKey());
    }

    @Test
    void theKeyIsNeverInTheErrors() {
        final String key = "k".repeat(501);
        final PlatformApiDataValidationException e = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validate("{\"apiKey\":\"" + key + "\"}"));
        for (ApiParameterError error : e.getErrors()) {
            assertFalse(String.valueOf(error.getValue()).contains(key));
            assertFalse(error.getDefaultUserMessage().contains(key));
        }
        assertFalse(validator.validate("{\"apiKey\":\"s3cret\"}").toString().contains("s3cret"));
    }

    @Test
    void somethingMustBeSentAndNothingElse() {
        assertEquals(List.of("validation.msg.fraudengine.no.parameters.for.update"), codes(() -> validator.validate("{}")));
        assertThrows(UnsupportedParameterException.class, () -> validator.validate("{\"baseUrl\":\"\",\"tenantId\":\"other\"}"));
        assertThrows(InvalidJsonException.class, () -> validator.validate(" "));
        assertEquals(List.of("validation.msg.fraudengine.apiKey.invalid"), codes(() -> validator.validate("{\"apiKey\":42}")));
    }

    @Test
    void urlRules() {
        assertTrue(FraudEngineUrls.isValid("http://localhost:8090"));
        assertTrue(FraudEngineUrls.isValid("HTTPS://fraud.example/base"));
        assertFalse(FraudEngineUrls.isValid(""));
        assertFalse(FraudEngineUrls.isValid(null));
    }

    private static List<String> codes(org.junit.jupiter.api.function.Executable call) {
        return assertThrows(PlatformApiDataValidationException.class, call).getErrors().stream()
                .map(ApiParameterError::getUserMessageGlobalisationCode).toList();
    }
}
