/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.department.service;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityAccessType;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityRelation;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityRelationRepositoryWrapper;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityToEntityMapping;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityToEntityMappingRepository;
import org.apache.fineract.infrastructure.entityaccess.exception.DepartmentNotMappedToOfficeException;
import org.apache.fineract.portfolio.department.domain.Department;
import org.apache.fineract.portfolio.department.domain.DepartmentRepository;
import org.apache.fineract.portfolio.department.exception.DepartmentNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OfficeDepartmentMappingValidator {

    private final DepartmentRepository departmentRepository;
    private final FineractEntityRelationRepositoryWrapper fineractEntityRelationRepositoryWrapper;
    private final FineractEntityToEntityMappingRepository entityMappingRepository;

    /**
     * Ensures department exists, is active, and is mapped to the office for the given as-of date (transaction date).
     */
    public void validateDepartmentAvailableForOffice(final Long departmentId, final Long officeId, final LocalDate asOfDate) {
        final Department department = this.departmentRepository.findById(departmentId)
                .orElseThrow(() -> new DepartmentNotFoundException(departmentId));
        if (!department.isActive()) {
            throw new DepartmentNotFoundException(departmentId);
        }
        if (!isMapped(officeId, departmentId, asOfDate != null ? asOfDate : DateUtils.getBusinessLocalDate())) {
            throw new DepartmentNotMappedToOfficeException(departmentId, officeId);
        }
    }

    public boolean isMapped(final Long officeId, final Long departmentId, final LocalDate asOfDate) {
        final FineractEntityRelation relation = this.fineractEntityRelationRepositoryWrapper
                .findOneByCodeName(FineractEntityAccessType.OFFICE_ACCESS_TO_DEPARTMENTS.getStr());
        final FineractEntityToEntityMapping mapping = this.entityMappingRepository.findListByProductId(relation, departmentId, officeId);
        if (mapping == null) {
            return false;
        }
        final LocalDate effective = asOfDate != null ? asOfDate : DateUtils.getBusinessLocalDate();
        if (mapping.getStartDate() != null && DateUtils.isBefore(effective, mapping.getStartDate())) {
            return false;
        }
        if (mapping.getEndDate() != null && DateUtils.isAfter(effective, mapping.getEndDate())) {
            return false;
        }
        return true;
    }
}
