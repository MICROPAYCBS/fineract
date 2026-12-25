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

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.closure.domain.GLClosureRepository;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.organisation.office.domain.Office;
import org.springframework.stereotype.Component;

/** The dates a till may post to the general ledger on, the same as for any other transaction. */
@Component
@RequiredArgsConstructor
public class TillPostingDates {

    private final GLClosureRepository closures;

    /** Refuses a date after the business date, or on or before the last day the branch has closed its books for. */
    public void requireOpen(final Office office, final LocalDate date) {
        if (date == null) {
            return;
        }
        if (DateUtils.isDateInTheFuture(date)) {
            throw new GeneralPlatformDomainRuleException("error.msg.till.date.in.the.future",
                    "The transaction date " + date + " is in the future.", date);
        }
        final GLClosure closure = this.closures.getLatestGLClosureByBranch(office.getId());
        if (closure != null && !date.isAfter(closure.getClosingDate())) {
            throw new GeneralPlatformDomainRuleException("error.msg.till.accounting.closed",
                    "The accounts of this branch are closed up to " + closure.getClosingDate() + ". Use a later transaction date.", date,
                    closure.getClosingDate());
        }
    }
}
