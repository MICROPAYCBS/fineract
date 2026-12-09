/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.audit.service;

public interface OrganizationWideAuditAccessReadService {

    /**
     * True when organization-wide audit view is enabled globally and the current user may view audit trails outside
     * their office hierarchy.
     */
    boolean isOrganizationWideAuditViewEnabledForCurrentUser();
}
