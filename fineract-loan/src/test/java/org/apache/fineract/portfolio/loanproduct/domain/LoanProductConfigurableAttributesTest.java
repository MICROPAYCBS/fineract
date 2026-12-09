/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.loanproduct.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonParser;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.loanproduct.LoanProductConstants;
import org.junit.jupiter.api.Test;

class LoanProductConfigurableAttributesTest {

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();

    @Test
    void readFlagUsesFallbackWhenKeyIsMissingOrNull() {
        assertThat(LoanProductConfigurableAttributes.readFlag(null, "interestType", Boolean.TRUE)).isTrue();
        final var overrides = JsonParser.parseString("{\"interestType\":false,\"amortizationType\":null}").getAsJsonObject();
        assertThat(LoanProductConfigurableAttributes.readFlag(overrides, LoanProductConstants.interestTypeParamName, Boolean.TRUE))
                .isFalse();
        assertThat(LoanProductConfigurableAttributes.readFlag(overrides, LoanProductConstants.amortizationTypeParamName, Boolean.TRUE))
                .isTrue();
        assertThat(LoanProductConfigurableAttributes.readFlag(overrides, LoanProductConstants.repaymentEveryParamName, Boolean.FALSE))
                .isFalse();
    }

    @Test
    void createFromDefaultsMissingFlagsToTrue() {
        final String json = "{\"allowAttributeOverrides\":{\"interestType\":false}}";
        final JsonCommand command = JsonCommand.from(json, JsonParser.parseString(json), this.fromJsonHelper, "LOANPRODUCT", null, null,
                null, null, null, null, null, null, null, null, null, null, null);

        final LoanProductConfigurableAttributes attributes = LoanProductConfigurableAttributes.createFrom(command);

        assertThat(attributes.getInterestMethodBoolean()).isFalse();
        assertThat(attributes.getAmortizationBoolean()).isTrue();
        assertThat(attributes.getRepaymentEveryBoolean()).isTrue();
        assertThat(attributes.getGraceOnArrearsAgingBoolean()).isTrue();
    }
}
