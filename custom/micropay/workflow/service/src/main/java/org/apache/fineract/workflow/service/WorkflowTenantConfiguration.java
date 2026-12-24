/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.service;

import static com.micropay.fineract.platform.configuration.MicropayGlobalConfigurationConstants.ENABLE_APPROVAL_WORKFLOWS;
import static com.micropay.fineract.platform.configuration.MicropayGlobalConfigurationConstants.REQUIRE_DIFFERENT_APPROVER_PER_WORKFLOW_STAGE;
import static org.apache.fineract.workflow.api.WorkflowApiConstants.MODULE_ENABLED_PROPERTY;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationPropertyData;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.infrastructure.configuration.exception.GlobalConfigurationPropertyNotFoundException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Tenant-level switch for the approval workflow engine, backed by the {@code enable-approval-workflows} global
 * configuration entry. Smaller institutions that do not need approval chains leave it disabled (the default) and
 * business transactions proceed without workflow approval; larger institutions opt in per tenant at runtime, without a
 * server restart. This complements the deployment-wide {@code fineract.module.workflow.enabled} property.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class WorkflowTenantConfiguration {

    private final GlobalConfigurationRepositoryWrapper globalConfigurationRepository;

    public boolean isApprovalWorkflowsEnabled() {
        return isEnabled(ENABLE_APPROVAL_WORKFLOWS);
    }

    /** Whether a user may approve only one stage of a request. Off by default, for teams with few approvers. */
    public boolean isDifferentApproverPerStageRequired() {
        return isEnabled(REQUIRE_DIFFERENT_APPROVER_PER_WORKFLOW_STAGE);
    }

    private boolean isEnabled(final String name) {
        try {
            final GlobalConfigurationPropertyData config = globalConfigurationRepository.findOneByNameWithNotFoundDetection(name);
            return config.isEnabled();
        } catch (final GlobalConfigurationPropertyNotFoundException e) {
            log.warn("Global configuration '{}' not found, defaulting to disabled", name);
            return false;
        }
    }
}
