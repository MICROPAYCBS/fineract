/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.subindustry.serialization;

import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class SubIndustryCommandFromApiJsonDeserializer {

    public static final String SUB_INDUSTRY_CODE = "subIndustryCode";
    public static final String SUB_INDUSTRY_NAME = "subIndustryName";
    public static final String DESCRIPTION = "description";
    public static final String INDUSTRY_ID = "industryId";
    public static final String REGULATORY_CODE = "regulatoryCode";
    public static final String RISK_LEVEL = "riskLevel";
    public static final String AML_RISK_LEVEL = "amlRiskLevel";
    public static final String CREDIT_RISK_LEVEL = "creditRiskLevel";
    public static final String PRIORITY = "priority";
    public static final String PROHIBITED = "prohibited";
    public static final String REQUIRES_EDD = "requiresEdd";
    public static final String EXPOSURE_LIMIT = "exposureLimit";
    public static final String EXPECTED_TURNOVER_MIN = "expectedTurnoverMin";
    public static final String EXPECTED_TURNOVER_MAX = "expectedTurnoverMax";
    public static final String STATUS = "status";
    public static final String RESOURCE = "SubIndustry";

    /** Optional values that an update clears when it sends null. */
    public static final Set<String> CLEARABLE_PARAMETERS = Set.of(DESCRIPTION, INDUSTRY_ID, REGULATORY_CODE, RISK_LEVEL, AML_RISK_LEVEL,
            CREDIT_RISK_LEVEL, EXPOSURE_LIMIT, EXPECTED_TURNOVER_MIN, EXPECTED_TURNOVER_MAX);

    private static final Set<String> SUPPORTED_PARAMETERS = new HashSet<>(Arrays.asList(SUB_INDUSTRY_CODE, SUB_INDUSTRY_NAME, DESCRIPTION,
            INDUSTRY_ID, REGULATORY_CODE, RISK_LEVEL, AML_RISK_LEVEL, CREDIT_RISK_LEVEL, PRIORITY, PROHIBITED, REQUIRES_EDD, EXPOSURE_LIMIT,
            EXPECTED_TURNOVER_MIN, EXPECTED_TURNOVER_MAX, STATUS));
    private static final List<String> STATUSES = List.of("ACTIVE", "INACTIVE");

    /** The columns hold 16 digits before the decimal point. */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999999.99");

    private final FromJsonHelper fromApiJsonHelper;

    public void validateForCreate(final String json) {
        validateSupported(json);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        final JsonElement element = this.fromApiJsonHelper.parse(json);
        validateCommonFields(element, validator, true);
        throwValidationErrors(errors);
    }

    public void validateForUpdate(final Long subIndustryId, final String json) {
        validateSupported(json);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        validator.reset().parameter("id").value(subIndustryId).notNull().integerGreaterThanZero();
        final JsonElement element = this.fromApiJsonHelper.parse(json);
        validateCommonFields(element, validator, false);
        throwValidationErrors(errors);
    }

    private void validateCommonFields(final JsonElement element, final DataValidatorBuilder validator, final boolean create) {
        if (create || this.fromApiJsonHelper.parameterExists(SUB_INDUSTRY_CODE, element)) {
            final String subIndustryCode = this.fromApiJsonHelper.extractStringNamed(SUB_INDUSTRY_CODE, element);
            validator.reset().parameter(SUB_INDUSTRY_CODE).value(subIndustryCode).notBlank().notExceedingLengthOf(20);
        }
        if (create || this.fromApiJsonHelper.parameterExists(SUB_INDUSTRY_NAME, element)) {
            final String subIndustryName = this.fromApiJsonHelper.extractStringNamed(SUB_INDUSTRY_NAME, element);
            validator.reset().parameter(SUB_INDUSTRY_NAME).value(subIndustryName).notBlank().notExceedingLengthOf(100);
        }
        if (this.fromApiJsonHelper.parameterExists(DESCRIPTION, element)) {
            final String description = this.fromApiJsonHelper.extractStringNamed(DESCRIPTION, element);
            validator.reset().parameter(DESCRIPTION).value(description).ignoreIfNull().notExceedingLengthOf(255);
        }
        if (this.fromApiJsonHelper.parameterExists(INDUSTRY_ID, element)) {
            final Long industryId = this.fromApiJsonHelper.extractLongNamed(INDUSTRY_ID, element);
            validator.reset().parameter(INDUSTRY_ID).value(industryId).ignoreIfNull().integerGreaterThanZero();
        }
        if (this.fromApiJsonHelper.parameterExists(REGULATORY_CODE, element)) {
            final String regulatoryCode = this.fromApiJsonHelper.extractStringNamed(REGULATORY_CODE, element);
            validator.reset().parameter(REGULATORY_CODE).value(regulatoryCode).ignoreIfNull().notExceedingLengthOf(30);
        }
        if (this.fromApiJsonHelper.parameterExists(RISK_LEVEL, element)) {
            final String riskLevel = this.fromApiJsonHelper.extractStringNamed(RISK_LEVEL, element);
            validator.reset().parameter(RISK_LEVEL).value(riskLevel).ignoreIfNull().notExceedingLengthOf(20);
        }
        if (this.fromApiJsonHelper.parameterExists(AML_RISK_LEVEL, element)) {
            final String amlRiskLevel = this.fromApiJsonHelper.extractStringNamed(AML_RISK_LEVEL, element);
            validator.reset().parameter(AML_RISK_LEVEL).value(amlRiskLevel).ignoreIfNull().notExceedingLengthOf(20);
        }
        if (this.fromApiJsonHelper.parameterExists(CREDIT_RISK_LEVEL, element)) {
            final String creditRiskLevel = this.fromApiJsonHelper.extractStringNamed(CREDIT_RISK_LEVEL, element);
            validator.reset().parameter(CREDIT_RISK_LEVEL).value(creditRiskLevel).ignoreIfNull().notExceedingLengthOf(20);
        }
        validateAmount(EXPOSURE_LIMIT, element, validator);
        final BigDecimal turnoverMin = validateAmount(EXPECTED_TURNOVER_MIN, element, validator);
        final BigDecimal turnoverMax = validateAmount(EXPECTED_TURNOVER_MAX, element, validator);
        validateTurnoverRange(turnoverMin, turnoverMax, validator);
        if (create || this.fromApiJsonHelper.parameterExists(STATUS, element)) {
            final String status = this.fromApiJsonHelper.extractStringNamed(STATUS, element);
            validator.reset().parameter(STATUS).value(status).ignoreIfNull().isOneOfTheseStringValues(STATUSES);
        }
    }

    /** Also compares an amount that is sent with the one that is stored. */
    public void validateTurnoverRange(final BigDecimal turnoverMin, final BigDecimal turnoverMax) {
        final List<ApiParameterError> errors = new ArrayList<>();
        validateTurnoverRange(turnoverMin, turnoverMax, new DataValidatorBuilder(errors).resource(RESOURCE));
        throwValidationErrors(errors);
    }

    private static void validateTurnoverRange(final BigDecimal turnoverMin, final BigDecimal turnoverMax,
            final DataValidatorBuilder validator) {
        if (turnoverMin != null && turnoverMax != null && turnoverMin.compareTo(turnoverMax) > 0) {
            validator.reset().parameter(EXPECTED_TURNOVER_MAX).failWithCode("must.be.greater.than.or.equal.to.expectedTurnoverMin");
        }
    }

    private BigDecimal validateAmount(final String parameter, final JsonElement element, final DataValidatorBuilder validator) {
        final BigDecimal amount = this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(parameter, element);
        validator.reset().parameter(parameter).value(amount).ignoreIfNull().zeroOrPositiveAmount().notGreaterThanMax(MAX_AMOUNT);
        return amount;
    }

    private void validateSupported(final String json) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }
        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        final Map<String, Object> request = this.fromApiJsonHelper.extractObjectMap(typeOfMap, json);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        for (final String key : request.keySet()) {
            if (!SUPPORTED_PARAMETERS.contains(key)) {
                validator.reset().parameter(key).failWithCode("is.not.one.of.expected.parameters");
            }
        }
        throwValidationErrors(errors);
    }

    private void throwValidationErrors(final List<ApiParameterError> errors) {
        if (!errors.isEmpty()) {
            throw new PlatformApiDataValidationException(errors);
        }
    }
}
