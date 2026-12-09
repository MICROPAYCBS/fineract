/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.integrationtests;

import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.client.models.CurrencyData;
import org.apache.fineract.integrationtests.common.organisation.CurrencyHelper;

/**
 * Ensures organisation currencies are selected so Micropay charge reads (which join {@code m_organisation_currency})
 * can see the charges the tests create.
 */
public final class MicropayCurrencyHelper {

    private MicropayCurrencyHelper() {}

    public static void ensureSelected(final String... currencyCodes) {
        final List<String> selected = new ArrayList<>(CurrencyHelper.getSelectedCurrencies().stream().map(CurrencyData::getCode).toList());
        boolean changed = false;
        for (String code : currencyCodes) {
            if (!selected.contains(code)) {
                selected.add(code);
                changed = true;
            }
        }
        if (changed) {
            CurrencyHelper.updateCurrencies(selected);
        }
    }
}
