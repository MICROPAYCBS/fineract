/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.closure.domain.GLClosureRepository;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.office.domain.Office;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TillPostingDatesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    private final GLClosureRepository closures = mock(GLClosureRepository.class);
    private final TillPostingDates dates = new TillPostingDates(this.closures);
    private final Office office = mock(Office.class);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        when(this.office.getId()).thenReturn(3L);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void todayAndEarlierAreOpenUntilTheBranchClosesItsBooks() {
        assertThatCode(() -> this.dates.requireOpen(this.office, TODAY)).doesNotThrowAnyException();
        assertThatCode(() -> this.dates.requireOpen(this.office, TODAY.minusYears(1))).doesNotThrowAnyException();
        assertThatCode(() -> this.dates.requireOpen(this.office, null)).as("a missing date is refused elsewhere")
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> this.dates.requireOpen(this.office, TODAY.plusDays(1)))
                .isInstanceOf(GeneralPlatformDomainRuleException.class).hasMessageContaining("future");
    }

    @Test
    void theClosingDateItselfIsClosed() {
        final GLClosure closure = mock(GLClosure.class);
        when(closure.getClosingDate()).thenReturn(TODAY.minusDays(5));
        when(this.closures.getLatestGLClosureByBranch(3L)).thenReturn(closure);
        assertThatThrownBy(() -> this.dates.requireOpen(this.office, TODAY.minusDays(5)))
                .isInstanceOf(GeneralPlatformDomainRuleException.class).hasMessageContaining("2026-12-10");
        assertThatThrownBy(() -> this.dates.requireOpen(this.office, TODAY.minusDays(6)))
                .isInstanceOf(GeneralPlatformDomainRuleException.class);
        assertThatCode(() -> this.dates.requireOpen(this.office, TODAY.minusDays(4))).doesNotThrowAnyException();
    }
}
