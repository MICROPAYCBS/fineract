/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.entityaccess.data;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.portfolio.charge.domain.ChargeRepositoryWrapper;
import org.apache.fineract.portfolio.department.domain.Department;
import org.apache.fineract.portfolio.department.domain.DepartmentRepository;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsProductRepository;
import org.apache.fineract.useradministration.domain.RoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FineractEntityDataValidatorOfficeDepartmentTest {

    @Mock
    private FromJsonHelper fromApiJsonHelper;
    @Mock
    private OfficeRepositoryWrapper officeRepositoryWrapper;
    @Mock
    private LoanProductRepository loanProductRepository;
    @Mock
    private SavingsProductRepository savingsProductRepository;
    @Mock
    private ChargeRepositoryWrapper chargeRepositoryWrapper;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private DepartmentRepository departmentRepository;

    private FineractEntityDataValidator validator;

    @BeforeEach
    void setUp() {
        this.validator = new FineractEntityDataValidator(this.fromApiJsonHelper, this.officeRepositoryWrapper, this.loanProductRepository,
                this.savingsProductRepository, this.chargeRepositoryWrapper, this.roleRepository, this.departmentRepository);
    }

    @Test
    void checkForEntityRel6ValidatesOfficeAndDepartment() {
        when(this.departmentRepository.findById(3L)).thenReturn(Optional.of(new Department()));

        this.validator.checkForEntity("6", 1L, 3L);

        verify(this.officeRepositoryWrapper).findOneWithNotFoundDetection(1L);
        verify(this.departmentRepository).findById(3L);
    }
}
