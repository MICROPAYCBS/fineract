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

import org.apache.fineract.useradministration.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Module-local repository for {@link Role}. The platform's RoleRepository lives in fineract-provider which depends on
 * this module, so it cannot be referenced from here without creating a circular dependency.
 */
public interface WorkflowRoleRepository extends JpaRepository<Role, Long> {}
