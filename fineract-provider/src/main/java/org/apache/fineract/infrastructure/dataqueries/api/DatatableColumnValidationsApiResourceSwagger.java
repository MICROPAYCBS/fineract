/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.dataqueries.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

final class DatatableColumnValidationsApiResourceSwagger {

    private DatatableColumnValidationsApiResourceSwagger() {}

    @Schema(description = "PutColumnValidationsRequest")
    public static final class PutColumnValidationsRequest {

        private PutColumnValidationsRequest() {}

        @Schema(description = "Columns whose regex, example and message are replaced. A column with all three empty loses its rule.")
        public List<ColumnValidation> columnValidations;
        @Schema(description = "Column names whose rules are removed.")
        public List<String> deleteColumnNames;
    }

    @Schema(description = "ColumnValidation")
    public static final class ColumnValidation {

        private ColumnValidation() {}

        @Schema(description = "Column name", example = "national_id")
        public String columnName;
        @Schema(description = "Validation regex. Empty together with example and message clears the rule.", example = "^[A-Z0-9]+$")
        public String validationRegex;
        @Schema(description = "Example value shown to the user", example = "CM12345678")
        public String validationExample;
        @Schema(description = "Message shown when the value does not match", example = "Enter a valid id")
        public String validationMessage;
    }
}
