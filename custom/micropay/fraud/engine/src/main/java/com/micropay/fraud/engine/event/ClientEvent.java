/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.event;

import java.time.LocalDate;

/**
 * A client being created or activated. Kept so rules can tell how new a client is, and screened against the watchlists.
 *
 * @param fullName
 *            the name to screen: first, middle and last name for a person, the full name for an entity
 */
public record ClientEvent(String tenantId, String eventKey, String eventType, Long clientId, LocalDate activationDate, Long officeId,
        String displayName, String fullName, LocalDate dateOfBirth, PartyType partyType) implements FineractEvent {
}
