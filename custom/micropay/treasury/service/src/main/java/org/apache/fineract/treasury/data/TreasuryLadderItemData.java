/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.data;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.apache.fineract.treasury.domain.TreasuryLadderItem;

public record TreasuryLadderItemData(Long id, String name, String direction, BigDecimal amount, String currencyCode, Long officeId,
        LocalDate oneOffDate, Integer dayOfMonth, LocalDate activeFrom, LocalDate activeTo, Long createdBy, Long lastEditedBy) {

    public static TreasuryLadderItemData from(final TreasuryLadderItem item) {
        return new TreasuryLadderItemData(item.getId(), item.getName(), item.getDirection().name(), item.getAmount(),
                item.getCurrencyCode(), item.getOfficeId(), item.getOneOffDate(), item.getDayOfMonth(), item.getActiveFrom(),
                item.getActiveTo(), item.getCreatedBy(), item.getLastEditedBy());
    }
}
