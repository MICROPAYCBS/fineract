/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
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
