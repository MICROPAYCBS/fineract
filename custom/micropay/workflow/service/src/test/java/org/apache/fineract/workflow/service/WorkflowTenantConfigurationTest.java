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
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationPropertyData;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationRepositoryWrapper;
import org.apache.fineract.infrastructure.configuration.exception.GlobalConfigurationPropertyNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WorkflowTenantConfigurationTest {

    @Mock
    private GlobalConfigurationRepositoryWrapper globalConfigurationRepository;

    @InjectMocks
    private WorkflowTenantConfiguration tenantConfiguration;

    @Test
    void enabledConfigurationEnablesWorkflows() {
        when(globalConfigurationRepository.findOneByNameWithNotFoundDetection(ENABLE_APPROVAL_WORKFLOWS))
                .thenReturn(new GlobalConfigurationPropertyData().setEnabled(true));

        assertThat(tenantConfiguration.isApprovalWorkflowsEnabled()).isTrue();
    }

    @Test
    void disabledConfigurationDisablesWorkflows() {
        when(globalConfigurationRepository.findOneByNameWithNotFoundDetection(ENABLE_APPROVAL_WORKFLOWS))
                .thenReturn(new GlobalConfigurationPropertyData().setEnabled(false));

        assertThat(tenantConfiguration.isApprovalWorkflowsEnabled()).isFalse();
    }

    @Test
    void aDifferentApproverPerStageIsRequiredOnlyWhenTheSettingIsOn() {
        when(globalConfigurationRepository.findOneByNameWithNotFoundDetection(REQUIRE_DIFFERENT_APPROVER_PER_WORKFLOW_STAGE))
                .thenReturn(new GlobalConfigurationPropertyData().setEnabled(true))
                .thenReturn(new GlobalConfigurationPropertyData().setEnabled(false))
                .thenThrow(new GlobalConfigurationPropertyNotFoundException(REQUIRE_DIFFERENT_APPROVER_PER_WORKFLOW_STAGE));

        assertThat(tenantConfiguration.isDifferentApproverPerStageRequired()).isTrue();
        assertThat(tenantConfiguration.isDifferentApproverPerStageRequired()).isFalse();
        assertThat(tenantConfiguration.isDifferentApproverPerStageRequired()).isFalse();
    }

    @Test
    void missingConfigurationDefaultsToDisabled() {
        when(globalConfigurationRepository.findOneByNameWithNotFoundDetection(ENABLE_APPROVAL_WORKFLOWS))
                .thenThrow(new GlobalConfigurationPropertyNotFoundException(ENABLE_APPROVAL_WORKFLOWS));

        assertThat(tenantConfiguration.isApprovalWorkflowsEnabled()).isFalse();
    }
}
