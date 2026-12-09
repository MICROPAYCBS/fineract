/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.dataqueries.data;

import java.io.Serializable;
import lombok.Getter;

/**
 * Optional string validation metadata for a datatable column.
 */
@Getter
public final class DatatableColumnValidationData implements Serializable {

    private final String validationRegex;
    private final String validationExample;
    private final String validationMessage;

    public DatatableColumnValidationData(final String validationRegex, final String validationExample, final String validationMessage) {
        this.validationRegex = validationRegex;
        this.validationExample = validationExample;
        this.validationMessage = validationMessage;
    }

    public boolean hasRules() {
        return validationRegex != null || validationExample != null || validationMessage != null;
    }
}
