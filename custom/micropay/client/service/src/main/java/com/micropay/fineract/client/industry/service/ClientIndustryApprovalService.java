/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.industry.service;

import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import com.micropay.fineract.client.industry.data.ClientIndustryStatusData;
import com.micropay.fineract.client.industry.service.ClientIndustryApprovalRepository.SubIndustry;
import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchClientAccessReadService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Approves a customer for a prohibited sub-industry, and shows the approvals. {@link ProhibitedIndustryRule} uses them.
 */
@Service
@RequiredArgsConstructor
public class ClientIndustryApprovalService {

    static final String SUB_INDUSTRY_ID_PARAM = "subIndustryId";
    static final String REASON_PARAM = "reason";
    static final int REASON_MAX_LENGTH = 500;

    private final PlatformSecurityContext context;
    private final ClientRepositoryWrapper clientRepository;
    private final CrossBranchClientAccessReadService crossBranchAccess;
    private final ConfigurationDomainService configurationDomainService;
    private final MicropayConfigurationService micropayConfiguration;
    private final FromJsonHelper fromJsonHelper;
    private final ClientIndustryApprovalRepository repository;

    @Transactional(readOnly = true)
    public ClientIndustryStatusData retrieve(final Long clientId) {
        this.context.authenticatedUser().validateHasReadPermission("CLIENT");
        final Client client = this.crossBranchAccess.isCrossBranchClientAccessEnabledForCurrentUser()
                ? this.clientRepository.findOneWithNotFoundDetection(clientId)
                : this.clientRepository.findOneInUserScope(clientId, false);
        final Long subIndustryId = client.getSubIndustryId();
        final SubIndustry subIndustry = subIndustryId == null ? null : this.repository.findSubIndustry(subIndustryId).orElse(null);
        return new ClientIndustryStatusData(clientId, this.micropayConfiguration.isProhibitedIndustryApprovalRequired(), subIndustryId,
                subIndustry == null ? null : subIndustry.name(), subIndustry != null && subIndustry.prohibited(),
                subIndustryId != null && this.repository.isApproved(clientId, subIndustryId), this.repository.findByClient(clientId));
    }

    /**
     * The request names the sub-industry, so that what was approved is what the approver saw. For an active customer it
     * is the one the customer will be moved to. With maker-checker on this task, the checker is stored as the approver,
     * and neither the maker nor the checker may be the user who created the customer.
     */
    @Transactional
    public CommandProcessingResult approve(final Long clientId, final JsonCommand command) {
        final AppUser user = this.context.authenticatedUser();
        final Request request = validate(command.json());
        final Client client = this.clientRepository.findOneInUserScope(clientId, false);
        if (!client.isPending() && !client.isActive()) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.industry.approval.wrong.status",
                    "Only a pending or active customer can be approved for a prohibited sub-industry", clientId);
        }
        final SubIndustry subIndustry = this.repository.findSubIndustry(request.subIndustryId())
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.client.sub.industry.id.invalid",
                        "Sub-industry with identifier " + request.subIndustryId() + " does not exist", request.subIndustryId()));
        if (!subIndustry.prohibited()) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.industry.approval.not.needed",
                    "The sub-industry " + subIndustry.name() + " is not prohibited, so it needs no approval", subIndustry.name());
        }
        if (this.repository.isApproved(clientId, request.subIndustryId())) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.industry.approval.exists",
                    "The sub-industry " + subIndustry.name() + " is already approved for this customer", subIndustry.name());
        }
        if (!this.configurationDomainService.isSameMakerCheckerEnabled()
                && Objects.equals(client.getCreatedBy().orElse(null), user.getId())) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.industry.approval.same.user",
                    "You created this customer, so another user must approve the prohibited sub-industry");
        }
        this.repository.insert(clientId, request.subIndustryId(), request.reason(), user.getId(), DateUtils.getAuditOffsetDateTime());
        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withOfficeId(client.officeId()) //
                .withClientId(clientId) //
                .withEntityId(clientId) //
                .with(Map.of(SUB_INDUSTRY_ID_PARAM, request.subIndustryId(), REASON_PARAM, request.reason())) //
                .build();
    }

    private record Request(Long subIndustryId, String reason) {
    }

    private Request validate(final String json) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }
        this.fromJsonHelper.checkForUnsupportedParameters(new TypeToken<Map<String, Object>>() {}.getType(), json,
                Set.of(SUB_INDUSTRY_ID_PARAM, REASON_PARAM));
        final JsonElement element = this.fromJsonHelper.parse(json);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource("client.industry.approval");
        final Long subIndustryId = this.fromJsonHelper.extractLongNamed(SUB_INDUSTRY_ID_PARAM, element);
        validator.reset().parameter(SUB_INDUSTRY_ID_PARAM).value(subIndustryId).notNull().longGreaterThanZero();
        final String reason = StringUtils.trimToNull(this.fromJsonHelper.extractStringNamed(REASON_PARAM, element));
        validator.reset().parameter(REASON_PARAM).value(reason).notBlank().notExceedingLengthOf(REASON_MAX_LENGTH);
        if (!errors.isEmpty()) {
            throw new PlatformApiDataValidationException(errors);
        }
        return new Request(subIndustryId, reason);
    }
}
