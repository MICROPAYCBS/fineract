/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.authority;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Which stages of a workflow a loan must pass, stage by stage, with the reason.
 */
public record AuthorityRoute(List<StageRoute> stages) {

    public static final String ALWAYS = "NO_AUTHORITY_RULES";
    public static final String MATCHED = "RULE_MATCHED";
    public static final String NOT_MATCHED = "NO_RULE_MATCHED";
    public static final String NO_DECISION = "NO_SCORING_DECISION";

    /**
     * @param required
     *            the stage applies to this loan
     * @param reason
     *            one of {@link #ALWAYS}, {@link #MATCHED}, {@link #NOT_MATCHED} or {@link #NO_DECISION}
     * @param matchedRuleIds
     *            the rules that require the stage
     */
    public record StageRoute(String stageCode, boolean required, String reason, List<Long> matchedRuleIds) {
    }

    public Set<String> skipped() {
        return this.stages.stream().filter(stage -> !stage.required()).map(StageRoute::stageCode).collect(Collectors.toSet());
    }
}
