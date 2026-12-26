/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.refdata;

import java.util.List;
import java.util.Locale;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;

/**
 * The risk levels of sectors, industries and sub-industries. The customer risk score counts a level that it does not
 * know as no risk, so no other value is accepted.
 */
public final class RiskLevels {

    private static final List<String> LEVELS = List.of("LOW", "MEDIUM", "HIGH");

    private RiskLevels() {}

    /** Accepts small letters too; {@link #stored(String)} gives the value to keep. */
    public static void validate(final DataValidatorBuilder validator, final String parameter, final String level) {
        validator.reset().parameter(parameter).value(level).ignoreIfNull().isOneOfTheseStringValues(LEVELS);
    }

    public static String stored(final String level) {
        return level == null ? null : level.toUpperCase(Locale.ROOT);
    }
}
