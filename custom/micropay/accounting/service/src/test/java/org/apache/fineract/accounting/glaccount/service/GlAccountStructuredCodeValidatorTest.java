/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.accounting.glaccount.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.glaccount.exception.GlAccountCodeCategoryMismatchException;
import org.apache.fineract.accounting.glaccount.exception.GlAccountCodeHeaderMismatchException;
import org.apache.fineract.accounting.glaccount.exception.GlAccountInvalidCodeFormatException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GlAccountStructuredCodeValidatorTest {

    @Mock
    private MicropayConfigurationService configurationDomainService;

    private GlAccountStructuredCodeValidator validator;

    @BeforeEach
    void setUp() {
        validator = new GlAccountStructuredCodeValidator(configurationDomainService);
    }

    @Test
    void skipsValidationWhenEnforcementDisabled() {
        when(configurationDomainService.isStructuredGlCodesEnforced()).thenReturn(false);

        assertThatCode(() -> validator.validateIfEnabled("4001", GLAccountType.INCOME.getValue())).doesNotThrowAnyException();
        assertThatCode(() -> validator.validateIfEnabled("120001", GLAccountType.ASSET.getValue(), "110000"))
                .doesNotThrowAnyException();
    }

    @Test
    void acceptsValidStructuredIncomeCode() {
        when(configurationDomainService.isStructuredGlCodesEnforced()).thenReturn(true);
        when(configurationDomainService.retrieveStructuredGlCodeLength()).thenReturn(6);

        assertThatCode(() -> validator.validateIfEnabled("400100", GLAccountType.INCOME.getValue())).doesNotThrowAnyException();
    }

    @Test
    void rejectsWrongLength() {
        assertThatThrownBy(() -> validator.validate("4001", GLAccountType.INCOME.getValue(), 6))
                .isInstanceOf(GlAccountInvalidCodeFormatException.class);
    }

    @Test
    void rejectsNonNumericCode() {
        assertThatThrownBy(() -> validator.validate("40A100", GLAccountType.INCOME.getValue(), 6))
                .isInstanceOf(GlAccountInvalidCodeFormatException.class);
    }

    @Test
    void rejectsCategoryMismatch() {
        assertThatThrownBy(() -> validator.validate("510000", GLAccountType.INCOME.getValue(), 6))
                .isInstanceOf(GlAccountCodeCategoryMismatchException.class);
    }

    @Test
    void derivesHeaderStemFromTrailingZeros() {
        assertThat(GlAccountStructuredCodeValidator.deriveHeaderStem("110000")).isEqualTo("110");
        assertThat(GlAccountStructuredCodeValidator.deriveHeaderStem("110500")).isEqualTo("1105");
        assertThat(GlAccountStructuredCodeValidator.deriveHeaderStem("100000")).isEqualTo("1");
    }

    @Test
    void acceptsChildCodeMatchingHeaderStem() {
        when(configurationDomainService.isStructuredGlCodesEnforced()).thenReturn(true);
        when(configurationDomainService.retrieveStructuredGlCodeLength()).thenReturn(6);

        assertThatCode(() -> validator.validateIfEnabled("110001", GLAccountType.ASSET.getValue(), "110000"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsChildCodeNotMatchingHeaderStem() {
        when(configurationDomainService.isStructuredGlCodesEnforced()).thenReturn(true);
        when(configurationDomainService.retrieveStructuredGlCodeLength()).thenReturn(6);

        assertThatThrownBy(() -> validator.validateIfEnabled("120001", GLAccountType.ASSET.getValue(), "110000"))
                .isInstanceOf(GlAccountCodeHeaderMismatchException.class);
    }

    @Test
    void rejectsChildCodeEqualToParentHeader() {
        when(configurationDomainService.isStructuredGlCodesEnforced()).thenReturn(true);
        when(configurationDomainService.retrieveStructuredGlCodeLength()).thenReturn(6);

        assertThatThrownBy(() -> validator.validateIfEnabled("110000", GLAccountType.ASSET.getValue(), "110000"))
                .isInstanceOf(GlAccountCodeHeaderMismatchException.class);
    }

    @Test
    void rejectsChildWhenParentHasNoTrailingZeros() {
        when(configurationDomainService.isStructuredGlCodesEnforced()).thenReturn(true);
        when(configurationDomainService.retrieveStructuredGlCodeLength()).thenReturn(6);

        assertThatThrownBy(() -> validator.validateIfEnabled("110124", GLAccountType.ASSET.getValue(), "110123"))
                .isInstanceOf(GlAccountCodeHeaderMismatchException.class);
    }
}
