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
 * How a match was made: by one of the automatic rules, by hand, or by explaining a line (with or without an adjusting
 * entry).
 */
public enum TreasuryReconMatchRule {

    REFERENCE, //
    SAME_DATE, //
    DATE_WINDOW, //
    MANUAL, //
    EXPLANATION; //

    public boolean isAutomatic() {
        return this == REFERENCE || this == SAME_DATE || this == DATE_WINDOW;
    }
}
