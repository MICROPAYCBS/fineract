/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.infrastructure.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.HashMap;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class MicropayReadReportingServiceImplUsableDefaultTest {

    @AfterEach
    void resetBusinessDate() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void usableDefaultResolvesTodayAndRejectsPlaceholders() {
        final HashMap<BusinessDateType, LocalDate> dates = new HashMap<>();
        dates.put(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 10, 11));
        ThreadLocalContextUtil.setBusinessDates(dates);

        assertEquals("2026-10-11", MicropayReadReportingServiceImpl.usableDefault("today", "date"));
        assertEquals("2026-10-11", MicropayReadReportingServiceImpl.usableDefault(" TODAY ", "DATE"));
        assertNull(MicropayReadReportingServiceImpl.usableDefault("n/a", "number"));
        assertNull(MicropayReadReportingServiceImpl.usableDefault("", "number"));
        assertNull(MicropayReadReportingServiceImpl.usableDefault("   ", "date"));
        assertNull(MicropayReadReportingServiceImpl.usableDefault(null, "date"));
        assertEquals("-1", MicropayReadReportingServiceImpl.usableDefault("-1", "number"));
        assertEquals("today", MicropayReadReportingServiceImpl.usableDefault("today", "string"));
    }
}
