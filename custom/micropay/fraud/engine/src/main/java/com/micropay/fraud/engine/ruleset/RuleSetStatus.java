/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.ruleset;

/**
 * What the engine is scoring one tenant with, for the staff app's Fraud &gt; Rules page.
 *
 * @param source
 *            FINERACT (read on the last sync), CACHE (kept from an earlier read: Fineract has not answered since the
 *            engine started) or PROPERTIES (never read: the engine's own fraud.* settings)
 * @param stale
 *            true when no read has succeeded for longer than fraud.rule-sets.stale-after-ms (or ever)
 */
public record RuleSetStatus(String tenantId, String source, Integer versionNo, String effectiveFrom, Integer nextVersionNo,
        String nextEffectiveFrom, String lastCheckedAt, String lastSuccessAt, String lastError, boolean stale) {
}
