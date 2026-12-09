/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.trust;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/** The e-money outstanding at the end of a date, by category, in a currency. */
public interface EMoneySource {

    EMoneySourceType type();

    /** Every category present; an empty map when there is no e-money (or, for imports, nothing for the date). */
    Map<EMoneyCategory, BigDecimal> outstanding(LocalDate asOf, String currencyCode);
}
