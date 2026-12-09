/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import java.util.List;
import org.apache.fineract.treasury.data.TreasuryAccountData;
import org.apache.fineract.treasury.data.TreasuryPositionData;
import org.apache.fineract.treasury.data.TreasuryPositionSummaryData;

public interface TreasuryAccountReadPlatformService {

    List<TreasuryAccountData> retrieveAccounts(Long officeId, String currencyCode, String accountType, String status);

    TreasuryAccountData retrieveAccount(Long accountId);

    TreasuryPositionData retrievePosition(Long accountId);

    /** Live positions of the active accounts, grouped by office and currency. */
    List<TreasuryPositionSummaryData> retrievePositions(Long officeId, String currencyCode);
}
