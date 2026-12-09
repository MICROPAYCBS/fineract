/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.domain;

import java.util.Optional;
import org.apache.fineract.useradministration.domain.Permission;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Module-local repository for {@link Permission}, used to validate that a workflow definition's task code references an
 * existing maker-checker task. The platform's PermissionRepository lives in fineract-provider which depends on this
 * module, so it cannot be referenced from here without creating a circular dependency.
 */
public interface WorkflowPermissionRepository extends JpaRepository<Permission, Long> {

    Optional<Permission> findOneByCode(String code);
}
