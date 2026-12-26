/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.platform.configuration;

import org.apache.fineract.organisation.monetary.domain.LegalTenderCaptureMode;

/**
 * Typed access to the Micropay global configuration entries. This is the Micropay counterpart of
 * {@link org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService}.
 */
public interface MicropayConfigurationService {

    boolean isCrossBranchServicingEnabled();

    boolean isPreventCashierOverdrawEnabled();

    boolean isRequireCashierForCashTransactionsEnabled();

    LegalTenderCaptureMode retrieveLegalTenderCaptureModeForCashTransactions();

    boolean isStructuredAccountNumberFormatsEnabled();

    boolean isStructuredGlCodesEnforced();

    int retrieveStructuredGlCodeLength();

    boolean isAllowDirectLoanRepaymentsEnabled();

    boolean isOrganizationWideAuditViewEnabled();

    /** Whether a customer needs a sub-industry, and an approval if that is prohibited, before it is active. */
    boolean isProhibitedIndustryApprovalRequired();

    Integer retrieveSessionIdleTimeoutMinutes();

    Integer retrieveSessionIdleWarningSeconds();

    /**
     * Maximum number of concurrent two-factor sessions allowed per user, or {@code null} when single-session
     * enforcement is disabled (unlimited sessions).
     */
    Integer retrieveMaxActiveSessions();

    Integer getGlBalanceSnapshotDailyRetentionDays();

    int retrieveChannelLimitIncreaseCoolingHours();
}
