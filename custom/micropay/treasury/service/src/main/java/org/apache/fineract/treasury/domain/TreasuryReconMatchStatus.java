/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.domain;

/**
 * An ACTIVE match ties its lines and journal entries together; an UNMATCHED one is kept for the audit trail and ties
 * nothing.
 */
public enum TreasuryReconMatchStatus {

    ACTIVE, //
    UNMATCHED; //
}
