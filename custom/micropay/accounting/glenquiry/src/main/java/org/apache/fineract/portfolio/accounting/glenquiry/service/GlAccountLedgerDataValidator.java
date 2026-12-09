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
import org.apache.fineract.portfolio.accounting.glenquiry.data.GlAccountLedgerRequest;
import org.springframework.stereotype.Component;

@Component
public class GlAccountLedgerDataValidator {

    public void validate(final GlAccountLedgerRequest request) {
        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors).resource("GLACCOUNT");

        baseDataValidator.reset().parameter("glAccountId").value(request.getGlAccountId()).notNull().longGreaterThanZero();
        baseDataValidator.reset().parameter("startDate").value(request.getStartDate()).notNull();
        baseDataValidator.reset().parameter("endDate").value(request.getEndDate()).notNull();
        baseDataValidator.reset().parameter("officeId").value(request.getOfficeId()).notNull().longGreaterThanZero();
        baseDataValidator.reset().parameter("currencyCode").value(request.getCurrencyCode()).notBlank().notExceedingLengthOf(3);
        baseDataValidator.reset().parameter("departmentId").value(request.getDepartmentId()).ignoreIfNull().longZeroOrGreater();

        if (request.getStartDate() != null && request.getEndDate() != null && request.getEndDate().isBefore(request.getStartDate())) {
            baseDataValidator.reset().parameter("endDate").failWithCode("cannot.be.before.startDate");
        }

        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException(dataValidationErrors);
        }
    }
}
