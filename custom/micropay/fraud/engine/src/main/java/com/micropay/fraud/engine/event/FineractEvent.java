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
 * An event from Fineract that the engine acts on.
 */
public sealed interface FineractEvent permits TransactionEvent, ClientEvent {

    String tenantId();

    String eventKey();
}
