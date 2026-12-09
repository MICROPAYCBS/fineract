/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.fx;

/** Where a rate came from, in the order a lookup prefers them on the same date: the official BoU rate first. */
public enum FxRateSource {

    BOU, //
    MANUAL, //
    IMPORT; //
}
