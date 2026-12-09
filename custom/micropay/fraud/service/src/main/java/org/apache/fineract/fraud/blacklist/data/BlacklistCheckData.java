/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.blacklist.data;

import java.util.List;

/**
 * Result of checking an identification number before a new customer is created: the existing customers holding that
 * number who have a blacklist entry in force. {@code blocksAccountOpening} is true when one of those entries blocks
 * account opening, in which case the new customer must not be onboarded.
 */
public record BlacklistCheckData(String identifier, boolean blocksAccountOpening, List<Match> matches) {

    public record Match(Long clientId, String clientName, String clientAccountNo, String identifierType, List<BlacklistEntryData> entries) {
    }
}
