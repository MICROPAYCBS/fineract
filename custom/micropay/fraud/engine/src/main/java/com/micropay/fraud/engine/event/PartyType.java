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

/**
 * Whether a client or a watchlist entry is a person or an organisation. {@code OTHER} covers listed vessels and
 * aircraft; {@code UNKNOWN} is a client whose legal form is not set.
 */
public enum PartyType {
    PERSON, ENTITY, OTHER, UNKNOWN
}
