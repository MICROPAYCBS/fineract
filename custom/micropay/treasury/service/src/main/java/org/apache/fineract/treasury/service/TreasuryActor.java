/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Who took a workflow step. Under maker-checker a command runs when the checker approves it, as the checker, so the
 * step belongs to the maker of the held command; otherwise it belongs to the current user.
 */
@Component
@RequiredArgsConstructor
public class TreasuryActor {

    private final PlatformSecurityContext context;
    private final JdbcTemplate jdbcTemplate;

    public Long userId(final JsonCommand command) {
        if (command.commandId() != null) {
            final List<Long> maker = this.jdbcTemplate.queryForList("SELECT maker_id FROM m_portfolio_command_source WHERE id = ?",
                    Long.class, command.commandId());
            if (!maker.isEmpty() && maker.getFirst() != null) {
                return maker.getFirst();
            }
        }
        return this.context.authenticatedUser().getId();
    }
}
