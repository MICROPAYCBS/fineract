/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.setup;

/**
 * Called in the activating transaction, on the request's thread (so in its tenant), when a rule set version has been
 * activated. Fineract's application events run on another thread, without the tenant, so they are not used for this.
 */
public interface TreasuryRuleSetActivationHook {

    void activated(Long ruleSetId, String code);
}
