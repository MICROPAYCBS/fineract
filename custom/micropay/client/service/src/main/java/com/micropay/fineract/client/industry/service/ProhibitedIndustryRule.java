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

import com.micropay.fineract.client.industry.service.ClientIndustryApprovalRepository.SubIndustry;
import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.springframework.stereotype.Component;

/**
 * While {@code require-prohibited-industry-approval} is on, an active customer has a sub-industry, and one that is
 * prohibited is approved for that customer. Does nothing while the setting is off.
 */
@Component
@RequiredArgsConstructor
public class ProhibitedIndustryRule {

    private final MicropayConfigurationService configuration;
    private final ClientIndustryApprovalRepository repository;

    /** For a customer that is about to become active, or is active and gets this sub-industry. */
    public void requireAllowed(final Long clientId, final Long subIndustryId) {
        if (!this.configuration.isProhibitedIndustryApprovalRequired()) {
            return;
        }
        final SubIndustry subIndustry = required(subIndustryId);
        if (subIndustry.prohibited() && !this.repository.isApproved(clientId, subIndustryId)) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.prohibited.industry.not.approved",
                    "The sub-industry " + subIndustry.name() + " is prohibited. It must be approved for this customer first.",
                    subIndustry.name());
        }
    }

    /** For a customer that is created as active, so that nobody can have approved it yet. */
    public void requireAllowedWhenCreatedActive(final Long subIndustryId) {
        if (!this.configuration.isProhibitedIndustryApprovalRequired()) {
            return;
        }
        final SubIndustry subIndustry = required(subIndustryId);
        if (subIndustry.prohibited()) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.prohibited.industry.cannot.be.created.active",
                    "The sub-industry " + subIndustry.name() + " is prohibited. Create the customer as not active, have the "
                            + "sub-industry approved, and then activate the customer.",
                    subIndustry.name());
        }
    }

    private SubIndustry required(final Long subIndustryId) {
        if (subIndustryId == null) {
            throw new GeneralPlatformDomainRuleException("error.msg.client.sub.industry.required",
                    "An active customer needs a sub-industry. Choose one first.");
        }
        return this.repository.findSubIndustry(subIndustryId)
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.client.sub.industry.id.invalid",
                        "Sub-industry with identifier " + subIndustryId + " does not exist", subIndustryId));
    }
}
