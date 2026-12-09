/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.entityaccess.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

/**
 * Thrown when a department is not mapped to the journal (or request) office via entity-to-entity mapping.
 */
public class DepartmentNotMappedToOfficeException extends AbstractPlatformDomainRuleException {

    public DepartmentNotMappedToOfficeException(final Long departmentId, final Long officeId) {
        super("error.msg.department.not.mapped.to.office",
                "Department with id " + departmentId + " is not available for office with id " + officeId + ".", departmentId, officeId);
    }
}
