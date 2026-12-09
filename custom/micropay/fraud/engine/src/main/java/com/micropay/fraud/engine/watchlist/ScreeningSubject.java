/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.watchlist;

import com.micropay.fraud.engine.event.PartyType;
import java.time.LocalDate;

/**
 * A client, or a name checked before onboarding (then {@code tenantId} and {@code clientId} are null).
 */
public record ScreeningSubject(String tenantId, Long clientId, String name, LocalDate dateOfBirth, PartyType partyType) {
}
