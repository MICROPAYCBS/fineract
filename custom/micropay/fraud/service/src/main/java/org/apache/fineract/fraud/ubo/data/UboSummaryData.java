/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ubo.data;

import java.math.BigDecimal;
import java.util.List;

/**
 * The beneficial owners of an organisation customer, with the total ownership of the active ones and whether one of
 * them holds at least the significant-ownership threshold (owners at or above it must be identified).
 */
public record UboSummaryData(Long clientId, boolean organisation, BigDecimal totalActiveOwnership, BigDecimal significantOwnershipThreshold,
        boolean hasSignificantOwner, List<UboData> owners) {
}
