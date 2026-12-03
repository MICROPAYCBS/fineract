/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
