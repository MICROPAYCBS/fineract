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

import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountEnquiryRequest;
import org.springframework.stereotype.Component;

@Component
public class GlAccountEnquiryDataValidator {

    public void validate(final GlAccountEnquiryRequest request) {
        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors).resource("GLACCOUNT");

        if (!request.hasAnyFilter()) {
            baseDataValidator.reset().parameter("filters").failWithCode("at.least.one.required");
        }
        baseDataValidator.reset().parameter("officeId").value(request.getOfficeId()).ignoreIfNull().longGreaterThanZero();
        baseDataValidator.reset().parameter("departmentId").value(request.getDepartmentId()).ignoreIfNull().longZeroOrGreater();
        baseDataValidator.reset().parameter("glPrefix").value(request.getGlPrefix()).ignoreIfNull().notExceedingLengthOf(100);
        baseDataValidator.reset().parameter("ledgerNumber").value(request.getLedgerNumber()).ignoreIfNull().notExceedingLengthOf(100);
        baseDataValidator.reset().parameter("currencyCode").value(request.getCurrencyCode()).ignoreIfNull().notExceedingLengthOf(3);
        baseDataValidator.reset().parameter("description").value(request.getDescription()).ignoreIfNull().notExceedingLengthOf(500);
        baseDataValidator.reset().parameter("type").value(request.getType()).ignoreIfNull().inMinMaxRange(1, 5);

        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException(dataValidationErrors);
        }
    }
}
