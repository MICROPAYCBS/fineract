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
package org.apache.fineract.fraud.ubo.service;

import static org.apache.fineract.fraud.ubo.service.UboConstants.IDENTIFICATION_NUMBER_MAX_LENGTH;
import static org.apache.fineract.fraud.ubo.service.UboConstants.IDENTIFICATION_NUMBER_PARAM;
import static org.apache.fineract.fraud.ubo.service.UboConstants.IDENTIFICATION_TYPE_ID_PARAM;
import static org.apache.fineract.fraud.ubo.service.UboConstants.LOCALE_PARAM;
import static org.apache.fineract.fraud.ubo.service.UboConstants.NATIONALITY_COUNTRY_ID_PARAM;
import static org.apache.fineract.fraud.ubo.service.UboConstants.OWNERSHIP_PERCENTAGE_PARAM;
import static org.apache.fineract.fraud.ubo.service.UboConstants.PEP_PARAM;
import static org.apache.fineract.fraud.ubo.service.UboConstants.RESOURCE_NAME;
import static org.apache.fineract.fraud.ubo.service.UboConstants.UBO_NAME_MAX_LENGTH;
import static org.apache.fineract.fraud.ubo.service.UboConstants.UBO_NAME_PARAM;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.fraud.ubo.data.UboData;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds, changes and deactivates the beneficial owners of organisation customers. The only rule enforced is that the
 * active owners together hold at most 100%.
 */
@Service
@RequiredArgsConstructor
public class UboWriteService {

    static final int LEGAL_FORM_ENTITY = 2;
    static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private static final Set<String> PARAMS = Set.of(UBO_NAME_PARAM, OWNERSHIP_PERCENTAGE_PARAM, IDENTIFICATION_TYPE_ID_PARAM,
            IDENTIFICATION_NUMBER_PARAM, NATIONALITY_COUNTRY_ID_PARAM, PEP_PARAM, LOCALE_PARAM);
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();

    private final PlatformSecurityContext context;
    private final FromJsonHelper fromJsonHelper;
    private final UboRepository repository;

    @Transactional
    public CommandProcessingResult create(Long clientId, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        requireOrganisation(clientId);
        final UboValues values = validate(command.json(), null);
        checkTotal(clientId, null, values.ownershipPercentage());
        final Long uboId = repository.insert(values, clientId, userId, DateUtils.getAuditOffsetDateTime());
        return result(command, clientId, uboId).with(Map.of(OWNERSHIP_PERCENTAGE_PARAM, values.ownershipPercentage())).build();
    }

    @Transactional
    public CommandProcessingResult update(Long clientId, Long uboId, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final UboData current = load(clientId, uboId);
        if (!current.isActive()) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.ubo.inactive",
                    "Beneficial owner " + uboId + " is inactive and cannot be changed", uboId);
        }
        final UboValues values = validate(command.json(), current);
        checkTotal(clientId, uboId, values.ownershipPercentage());
        repository.update(uboId, values, userId, DateUtils.getAuditOffsetDateTime());
        return result(command, clientId, uboId).with(Map.of(OWNERSHIP_PERCENTAGE_PARAM, values.ownershipPercentage())).build();
    }

    @Transactional
    public CommandProcessingResult deactivate(Long clientId, Long uboId, JsonCommand command) {
        final Long userId = context.authenticatedUser().getId();
        final UboData current = load(clientId, uboId);
        if (!current.isActive()) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.ubo.already.inactive",
                    "Beneficial owner " + uboId + " is already inactive", uboId);
        }
        repository.deactivate(uboId, userId, DateUtils.getAuditOffsetDateTime());
        return result(command, clientId, uboId).with(Map.of("status", UboData.INACTIVE)).build();
    }

    private void requireOrganisation(Long clientId) {
        final int legalForm = repository.findClientLegalForm(clientId).orElseThrow(() -> new ClientNotFoundException(clientId));
        if (legalForm != LEGAL_FORM_ENTITY) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.ubo.not.organisation",
                    "Beneficial owners can only be recorded for organisation customers", clientId);
        }
    }

    private void checkTotal(Long clientId, Long excludedUboId, BigDecimal ownership) {
        final BigDecimal total = repository.totalActiveOwnership(clientId, excludedUboId).add(ownership);
        if (total.compareTo(HUNDRED) > 0) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.ubo.ownership.exceeds.100",
                    "Active beneficial owners would together hold " + total.stripTrailingZeros().toPlainString()
                            + "%; the total cannot exceed 100%",
                    total);
        }
    }

    private UboData load(Long clientId, Long uboId) {
        return repository.findById(uboId).filter(u -> u.clientId().equals(clientId))
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.client.ubo.id.invalid",
                        "Beneficial owner " + uboId + " of client " + clientId + " does not exist", uboId));
    }

    UboValues validate(String json, UboData current) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }
        fromJsonHelper.checkForUnsupportedParameters(MAP_TYPE, json, PARAMS);
        final JsonElement element = fromJsonHelper.parse(json);
        if (element == null || !element.isJsonObject()) {
            throw new InvalidJsonException();
        }
        final JsonObject object = element.getAsJsonObject();
        final boolean create = current == null;
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE_NAME);

        String name = create ? null : current.uboName();
        if (create || object.has(UBO_NAME_PARAM)) {
            name = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(UBO_NAME_PARAM, element));
            validator.reset().parameter(UBO_NAME_PARAM).value(name).notBlank().notExceedingLengthOf(UBO_NAME_MAX_LENGTH);
        }

        BigDecimal ownership = create ? null : current.ownershipPercentage();
        if (create || object.has(OWNERSHIP_PERCENTAGE_PARAM)) {
            ownership = object.has(LOCALE_PARAM) ? fromJsonHelper.extractBigDecimalWithLocaleNamed(OWNERSHIP_PERCENTAGE_PARAM, element)
                    : fromJsonHelper.extractBigDecimalNamed(OWNERSHIP_PERCENTAGE_PARAM, element, Locale.ENGLISH);
            validator.reset().parameter(OWNERSHIP_PERCENTAGE_PARAM).value(ownership).notNull().positiveAmount().notGreaterThanMax(HUNDRED);
            if (ownership != null && ownership.scale() > 2) {
                validator.reset().parameter(OWNERSHIP_PERCENTAGE_PARAM).value(ownership).failWithCodeAndMessage("too.many.decimals",
                        "Ownership can have at most two decimals");
            }
        }

        Long identificationTypeId = create ? null : current.identificationTypeId();
        if (object.has(IDENTIFICATION_TYPE_ID_PARAM)) {
            identificationTypeId = fromJsonHelper.extractLongNamed(IDENTIFICATION_TYPE_ID_PARAM, element);
            if (identificationTypeId != null && !repository.isCodeValueOf(identificationTypeId, UboConstants.IDENTIFIER_CODE_NAME)) {
                validator.reset().parameter(IDENTIFICATION_TYPE_ID_PARAM).value(identificationTypeId).failWithCodeAndMessage("invalid",
                        "Identification type must be a value of the " + UboConstants.IDENTIFIER_CODE_NAME + " code");
            }
        }

        String identificationNumber = create ? null : current.identificationNumber();
        if (object.has(IDENTIFICATION_NUMBER_PARAM)) {
            identificationNumber = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(IDENTIFICATION_NUMBER_PARAM, element));
            validator.reset().parameter(IDENTIFICATION_NUMBER_PARAM).value(identificationNumber).ignoreIfNull()
                    .notExceedingLengthOf(IDENTIFICATION_NUMBER_MAX_LENGTH);
        }

        Long nationalityCountryId = create ? null : current.nationalityCountryId();
        if (object.has(NATIONALITY_COUNTRY_ID_PARAM)) {
            nationalityCountryId = fromJsonHelper.extractLongNamed(NATIONALITY_COUNTRY_ID_PARAM, element);
            if (nationalityCountryId != null && !repository.isCodeValueOf(nationalityCountryId, UboConstants.COUNTRY_CODE_NAME)) {
                validator.reset().parameter(NATIONALITY_COUNTRY_ID_PARAM).value(nationalityCountryId).failWithCodeAndMessage("invalid",
                        "Nationality must be a value of the " + UboConstants.COUNTRY_CODE_NAME + " code");
            }
        }

        boolean pep = !create && current.pep();
        if (object.has(PEP_PARAM)) {
            pep = Boolean.TRUE.equals(fromJsonHelper.extractBooleanNamed(PEP_PARAM, element));
        }

        validator.throwValidationErrors();
        return new UboValues(name, ownership, identificationTypeId, identificationNumber, nationalityCountryId, pep);
    }

    private static CommandProcessingResultBuilder result(JsonCommand command, Long clientId, Long uboId) {
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withClientId(clientId).withEntityId(uboId);
    }
}
