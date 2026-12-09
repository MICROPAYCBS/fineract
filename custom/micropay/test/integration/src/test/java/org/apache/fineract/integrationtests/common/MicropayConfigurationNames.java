/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.common;

/**
 * Names of Micropay {@code c_configuration} entries and permissions used by the fork integration tests.
 *
 * Mirrors {@code com.micropay.fineract.platform.configuration.MicropayGlobalConfigurationConstants} and
 * {@code org.apache.fineract.infrastructure.audit.api.OrganizationWideAuditConstants} in {@code custom/micropay}. The
 * integration tests deliberately have no compile dependency on custom modules: they exercise the HTTP contract of the
 * Micropay distribution, so the names are duplicated here and checked by the tests themselves.
 */
public final class MicropayConfigurationNames {

    public static final String ENFORCE_STRUCTURED_GL_CODES = "enforce-structured-gl-codes";
    public static final String STRUCTURED_GL_CODE_LENGTH = "structured-gl-code-length";
    public static final String ENABLE_ORGANIZATION_WIDE_AUDIT_VIEW = "enable-organization-wide-audit-view";
    public static final String VIEW_ORGANIZATION_AUDIT_PERMISSION = "VIEW_ORGANIZATION_AUDIT";

    private MicropayConfigurationNames() {}
}
