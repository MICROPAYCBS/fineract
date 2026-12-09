/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.accounting.glenquiry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountEnquiryRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GlAccountEnquiryDataValidatorTest {

    private GlAccountEnquiryDataValidator validator;

    @BeforeEach
    void setUp() {
        validator = new GlAccountEnquiryDataValidator();
    }

    @Test
    void rejectsWhenNoFiltersProvided() {
        final GlAccountEnquiryRequest request = GlAccountEnquiryRequest.builder().build();

        assertThatThrownBy(() -> validator.validate(request)).isInstanceOf(PlatformApiDataValidationException.class).satisfies(ex -> {
            final PlatformApiDataValidationException validationException = (PlatformApiDataValidationException) ex;
            assertThat(validationException.getErrors())
                    .anySatisfy(error -> assertThat(error.getUserMessageGlobalisationCode()).contains("filters.at.least.one.required"));
        });
    }

    @Test
    void acceptsGlPrefixOnly() {
        validator.validate(GlAccountEnquiryRequest.builder().glPrefix("1").build());
    }

    @Test
    void acceptsOfficeIdOnly() {
        validator.validate(GlAccountEnquiryRequest.builder().officeId(1L).build());
    }

    @Test
    void acceptsDisabledOnly() {
        validator.validate(GlAccountEnquiryRequest.builder().disabled(false).build());
    }

    @Test
    void acceptsDepartmentIdOnly() {
        validator.validate(GlAccountEnquiryRequest.builder().departmentId(2L).build());
    }

    @Test
    void acceptsCurrencyCodeOnly() {
        validator.validate(GlAccountEnquiryRequest.builder().currencyCode("UGX").build());
    }

    @Test
    void acceptsDescriptionOnly() {
        validator.validate(GlAccountEnquiryRequest.builder().description("cash").build());
    }

    @Test
    void rejectsExcludeZeroBalanceAlone() {
        assertThatThrownBy(() -> validator.validate(GlAccountEnquiryRequest.builder().excludeZeroBalance(false).build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
        assertThatThrownBy(() -> validator.validate(GlAccountEnquiryRequest.builder().excludeZeroBalance(true).build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void rejectsBlankDescriptionAlone() {
        assertThatThrownBy(() -> validator.validate(GlAccountEnquiryRequest.builder().description("   ").build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void rejectsNonPositiveOfficeId() {
        assertThatThrownBy(() -> validator.validate(GlAccountEnquiryRequest.builder().officeId(0L).build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void acceptsUnassignedDepartmentId() {
        validator.validate(GlAccountEnquiryRequest.builder().departmentId(0L).build());
    }

    @Test
    void rejectsNegativeDepartmentId() {
        assertThatThrownBy(() -> validator.validate(GlAccountEnquiryRequest.builder().departmentId(-1L).build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void rejectsAsOfDateAlone() {
        assertThatThrownBy(
                () -> validator.validate(GlAccountEnquiryRequest.builder().asOfDate(java.time.LocalDate.of(2026, 5, 31)).build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }

    @Test
    void acceptsAccountTypeOnly() {
        validator.validate(GlAccountEnquiryRequest.builder().type(4).build());
    }

    @Test
    void rejectsAccountTypeOutsideChart() {
        assertThatThrownBy(() -> validator.validate(GlAccountEnquiryRequest.builder().type(0).build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
        assertThatThrownBy(() -> validator.validate(GlAccountEnquiryRequest.builder().type(6).build()))
                .isInstanceOf(PlatformApiDataValidationException.class);
    }
}
