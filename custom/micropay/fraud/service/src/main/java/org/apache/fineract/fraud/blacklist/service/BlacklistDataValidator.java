/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.fraud.blacklist.service;

import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.AML_RELEVANT_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.CATEGORY_CODE_MAX_LENGTH;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.CATEGORY_CODE_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.CATEGORY_ID_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.CATEGORY_RESOURCE_NAME;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.COMMENTS_MAX_LENGTH;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.COMMENTS_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.DATE_FORMAT_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.DESCRIPTION_MAX_LENGTH;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.DESCRIPTION_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.END_DATE_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.LOCALE_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.NOTE_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.REASON_ID_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.REFERENCE_MAX_LENGTH;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.REFERENCE_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.REGULATORY_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.RESOURCE_NAME;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.REVIEW_DATE_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.RISK_ID_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.RISK_LEVEL_MAX_LENGTH;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.RISK_LEVEL_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.SOURCE_TYPE_PARAM;
import static org.apache.fineract.fraud.blacklist.service.BlacklistConstants.START_DATE_PARAM;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.fraud.blacklist.data.BlacklistCategoryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistEntryData;
import org.apache.fineract.fraud.blacklist.data.BlacklistFlag;
import org.apache.fineract.fraud.blacklist.data.BlacklistSourceType;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.springframework.stereotype.Component;

/**
 * Validates blacklist entry and category requests and turns them into values to store. An update only changes the
 * fields it sends.
 */
@Component
@RequiredArgsConstructor
public class BlacklistDataValidator {

    private static final Set<String> ENTRY_PARAMS;
    private static final Set<String> REMOVE_PARAMS = Set.of(NOTE_PARAM);
    private static final Set<String> CATEGORY_PARAMS = Set.of(CATEGORY_CODE_PARAM, DESCRIPTION_PARAM, RISK_LEVEL_PARAM, REGULATORY_PARAM,
            AML_RELEVANT_PARAM);
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();

    static {
        final Set<String> params = new HashSet<>(Set.of(REASON_ID_PARAM, CATEGORY_ID_PARAM, RISK_ID_PARAM, SOURCE_TYPE_PARAM,
                REFERENCE_PARAM, START_DATE_PARAM, END_DATE_PARAM, REVIEW_DATE_PARAM, COMMENTS_PARAM, DATE_FORMAT_PARAM, LOCALE_PARAM));
        Arrays.stream(BlacklistFlag.values()).map(BlacklistFlag::paramName).forEach(params::add);
        ENTRY_PARAMS = Set.copyOf(params);
    }

    private final FromJsonHelper fromJsonHelper;
    private final BlacklistRepository repository;

    /**
     * Validates a create ({@code current} null) or update request and returns the entry's resulting values. A source
     * that implies a tag (watchlist, fraud alert, credit bureau) always sets it.
     */
    public BlacklistEntryValues validateEntry(String json, BlacklistEntryData current, LocalDate today) {
        final JsonElement element = parse(json, ENTRY_PARAMS);
        final JsonObject object = element.getAsJsonObject();
        final boolean create = current == null;
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE_NAME);

        Long reasonId = create ? null : current.getReasonId();
        if (create || object.has(REASON_ID_PARAM)) {
            reasonId = fromJsonHelper.extractLongNamed(REASON_ID_PARAM, element);
            validator.reset().parameter(REASON_ID_PARAM).value(reasonId).notNull().longGreaterThanZero();
            if (reasonId != null && reasonId > 0 && !repository.isBlacklistReason(reasonId)) {
                validator.reset().parameter(REASON_ID_PARAM).value(reasonId).failWithCodeAndMessage("not.a.blacklist.reason",
                        "Reason must be a value of the " + BlacklistConstants.REASON_CODE_NAME + " code");
            }
        }

        Long categoryId = create ? null : current.getCategoryId();
        if (object.has(CATEGORY_ID_PARAM)) {
            categoryId = fromJsonHelper.extractLongNamed(CATEGORY_ID_PARAM, element);
            if (categoryId != null && repository.findCategory(categoryId).isEmpty()) {
                validator.reset().parameter(CATEGORY_ID_PARAM).value(categoryId).failWithCodeAndMessage("not.found",
                        "Category does not exist");
            }
        }

        Long riskId = create ? null : current.getRiskId();
        if (object.has(RISK_ID_PARAM)) {
            riskId = fromJsonHelper.extractLongNamed(RISK_ID_PARAM, element);
            if (riskId != null && !repository.riskExists(riskId)) {
                validator.reset().parameter(RISK_ID_PARAM).value(riskId).failWithCodeAndMessage("not.found", "Risk does not exist");
            }
        }

        BlacklistSourceType sourceType = create ? BlacklistSourceType.MANUAL : current.getSourceType();
        if (object.has(SOURCE_TYPE_PARAM)) {
            final String value = fromJsonHelper.extractStringNamed(SOURCE_TYPE_PARAM, element);
            validator.reset().parameter(SOURCE_TYPE_PARAM).value(value).notBlank()
                    .isOneOfTheseStringValues(Arrays.stream(BlacklistSourceType.values()).map(Enum::name).toList());
            if (value != null && Arrays.stream(BlacklistSourceType.values()).anyMatch(s -> s.name().equals(value))) {
                sourceType = BlacklistSourceType.valueOf(value);
            }
        }

        String reference = create ? null : current.getReference();
        if (object.has(REFERENCE_PARAM)) {
            reference = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(REFERENCE_PARAM, element));
            validator.reset().parameter(REFERENCE_PARAM).value(reference).ignoreIfNull().notExceedingLengthOf(REFERENCE_MAX_LENGTH);
        }

        String comments = create ? null : current.getComments();
        if (object.has(COMMENTS_PARAM)) {
            comments = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(COMMENTS_PARAM, element));
            validator.reset().parameter(COMMENTS_PARAM).value(comments).ignoreIfNull().notExceedingLengthOf(COMMENTS_MAX_LENGTH);
        }

        LocalDate startDate = create ? today : current.startLocalDate();
        if (object.has(START_DATE_PARAM)) {
            startDate = fromJsonHelper.extractLocalDateNamed(START_DATE_PARAM, element);
            validator.reset().parameter(START_DATE_PARAM).value(startDate).notNull();
        }
        LocalDate endDate = create ? null : current.endLocalDate();
        if (object.has(END_DATE_PARAM)) {
            endDate = fromJsonHelper.extractLocalDateNamed(END_DATE_PARAM, element);
        }
        LocalDate reviewDate = create ? null : current.reviewLocalDate();
        if (object.has(REVIEW_DATE_PARAM)) {
            reviewDate = fromJsonHelper.extractLocalDateNamed(REVIEW_DATE_PARAM, element);
        }
        if (startDate != null && endDate != null) {
            validator.reset().parameter(END_DATE_PARAM).value(endDate).validateDateAfterOrEqual(startDate);
        }
        if (startDate != null && reviewDate != null) {
            validator.reset().parameter(REVIEW_DATE_PARAM).value(reviewDate).validateDateAfterOrEqual(startDate);
        }

        final Set<BlacklistFlag> flags = create ? EnumSet.noneOf(BlacklistFlag.class) : EnumSet.copyOf(current.flags());
        for (BlacklistFlag flag : BlacklistFlag.values()) {
            if (object.has(flag.paramName())) {
                final Boolean value = fromJsonHelper.extractBooleanNamed(flag.paramName(), element);
                validator.reset().parameter(flag.paramName()).value(value).notNull();
                if (Boolean.TRUE.equals(value)) {
                    flags.add(flag);
                } else {
                    flags.remove(flag);
                }
            }
        }
        if (sourceType.impliedTag() != null) {
            flags.add(sourceType.impliedTag());
        }

        validator.throwValidationErrors();
        return new BlacklistEntryValues(reasonId, categoryId, riskId, sourceType, reference, startDate, endDate, reviewDate, flags,
                comments);
    }

    public String validateRemove(String json) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        final JsonElement element = parse(json, REMOVE_PARAMS);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE_NAME);
        final String note = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(NOTE_PARAM, element));
        validator.reset().parameter(NOTE_PARAM).value(note).ignoreIfNull().notExceedingLengthOf(COMMENTS_MAX_LENGTH);
        validator.throwValidationErrors();
        return note;
    }

    public BlacklistCategoryData validateCategory(String json, BlacklistCategoryData current) {
        final JsonElement element = parse(json, CATEGORY_PARAMS);
        final JsonObject object = element.getAsJsonObject();
        final boolean create = current == null;
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(CATEGORY_RESOURCE_NAME);

        String code = create ? null : current.categoryCode();
        if (create || object.has(CATEGORY_CODE_PARAM)) {
            code = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(CATEGORY_CODE_PARAM, element));
            validator.reset().parameter(CATEGORY_CODE_PARAM).value(code).notBlank().notExceedingLengthOf(CATEGORY_CODE_MAX_LENGTH);
            if (code != null) {
                code = code.toUpperCase(Locale.ROOT);
                if (repository.categoryCodeTaken(code, create ? null : current.id())) {
                    validator.reset().parameter(CATEGORY_CODE_PARAM).value(code).failWithCodeAndMessage("duplicate",
                            "A category with this code already exists");
                }
            }
        }
        String description = create ? null : current.description();
        if (object.has(DESCRIPTION_PARAM)) {
            description = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(DESCRIPTION_PARAM, element));
            validator.reset().parameter(DESCRIPTION_PARAM).value(description).ignoreIfNull().notExceedingLengthOf(DESCRIPTION_MAX_LENGTH);
        }
        String riskLevel = create ? null : current.riskLevel();
        if (object.has(RISK_LEVEL_PARAM)) {
            riskLevel = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(RISK_LEVEL_PARAM, element));
            validator.reset().parameter(RISK_LEVEL_PARAM).value(riskLevel).ignoreIfNull().notExceedingLengthOf(RISK_LEVEL_MAX_LENGTH);
        }
        boolean regulatory = !create && current.regulatory();
        if (object.has(REGULATORY_PARAM)) {
            regulatory = Boolean.TRUE.equals(fromJsonHelper.extractBooleanNamed(REGULATORY_PARAM, element));
        }
        boolean amlRelevant = !create && current.amlRelevant();
        if (object.has(AML_RELEVANT_PARAM)) {
            amlRelevant = Boolean.TRUE.equals(fromJsonHelper.extractBooleanNamed(AML_RELEVANT_PARAM, element));
        }
        validator.throwValidationErrors();
        return new BlacklistCategoryData(create ? null : current.id(), code, description, riskLevel, regulatory, amlRelevant);
    }

    private JsonElement parse(String json, Set<String> supported) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }
        fromJsonHelper.checkForUnsupportedParameters(MAP_TYPE, json, supported);
        final JsonElement element = fromJsonHelper.parse(json);
        if (element == null || !element.isJsonObject()) {
            throw new InvalidJsonException();
        }
        return element;
    }

}
