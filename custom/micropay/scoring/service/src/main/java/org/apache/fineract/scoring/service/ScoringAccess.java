/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.service;

import static org.apache.fineract.scoring.api.ScoringApiConstants.MODULE_ENABLED_PROPERTY;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchClientAccessReadService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.portfolio.loanaccount.exception.LoanNotFoundException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Branch limits of the scoring requests, the same as for the client and loan themselves: a client or loan outside the
 * user's offices is not found, unless the user may view the clients of other branches, and only the user's own offices
 * can be changed. The scoring that runs by itself, at approval or at night, is not limited.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class ScoringAccess {

    private final PlatformSecurityContext context;
    private final CrossBranchClientAccessReadService crossBranchClientAccess;
    private final JdbcTemplate jdbcTemplate;

    public void requireReadableClient(final Long clientId) {
        final List<String> office = this.jdbcTemplate.queryForList(
                "SELECT o.hierarchy FROM m_client c JOIN m_office o ON o.id = c.office_id WHERE c.id = ?", String.class, clientId);
        if (office.isEmpty() || !readable(office.getFirst())) {
            throw new ClientNotFoundException(clientId);
        }
    }

    public void requireReadableLoan(final Long loanId) {
        if (!readable(officeOfLoan(loanId))) {
            throw new LoanNotFoundException(loanId);
        }
    }

    public void requireOwnLoan(final Long loanId) {
        this.context.validateAccessRights(officeOfLoan(loanId));
    }

    private String officeOfLoan(final Long loanId) {
        final List<String> office = this.jdbcTemplate.queryForList(
                "SELECT o.hierarchy FROM m_loan l LEFT JOIN m_client c ON c.id = l.client_id LEFT JOIN m_group g ON g.id = l.group_id"
                        + " JOIN m_office o ON o.id = COALESCE(c.office_id, g.office_id) WHERE l.id = ?",
                String.class, loanId);
        if (office.isEmpty()) {
            throw new LoanNotFoundException(loanId);
        }
        return office.getFirst();
    }

    private boolean readable(final String hierarchy) {
        return hierarchy.startsWith(this.context.officeHierarchy())
                || this.crossBranchClientAccess.isCrossBranchClientAccessEnabledForCurrentUser();
    }
}
