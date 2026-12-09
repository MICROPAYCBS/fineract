/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.goaml;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Turns our country names (values of the COUNTRY code) into ISO 3166 alpha-2 codes: the configured names first, then
 * the English names Java knows, then a name that already is a two-letter code.
 */
public final class FiaCountryCodes {

    private static final Map<String, String> BY_ENGLISH_NAME = new HashMap<>();

    static {
        for (String code : Locale.getISOCountries()) {
            BY_ENGLISH_NAME.put(Locale.of("", code).getDisplayCountry(Locale.ENGLISH).toLowerCase(Locale.ROOT), code);
        }
    }

    private FiaCountryCodes() {}

    public static String iso2(String name, Map<String, String> configured) {
        if (name == null || name.isBlank()) {
            return null;
        }
        final String fromConfig = FiaGoAmlSettings.lookup(configured, name);
        if (fromConfig != null) {
            return fromConfig.toUpperCase(Locale.ROOT);
        }
        final String known = BY_ENGLISH_NAME.get(name.trim().toLowerCase(Locale.ROOT));
        if (known != null) {
            return known;
        }
        final String trimmed = name.trim();
        return trimmed.length() == 2 && trimmed.chars().allMatch(Character::isLetter) ? trimmed.toUpperCase(Locale.ROOT) : null;
    }
}
