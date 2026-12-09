/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.data;

import io.swagger.v3.oas.annotations.media.Schema;
import java.io.Serial;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Contact type create or update request")
public class ContactTypeRequest implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "Contact type code. Required on create and when supplied on update. Maximum length 20.", example = "MOBILE", maxLength = 20)
    private String typeCode;

    @Schema(description = "Contact type name. Required on create and when supplied on update. Maximum length 100.", example = "Mobile phone", maxLength = 100)
    private String typeName;

    @Schema(description = "Example value shown when a contact fails validation. Optional. Maximum length 255.", example = "256700000000", maxLength = 255)
    private String example;

    @Schema(description = "Regular expression the contact value must match. Optional. Maximum length 500. Must be a compilable Java regular expression.", example = "^256[0-9]{9}$", maxLength = 500)
    private String validationRegex;

    @Schema(description = "Whether a client must have at least one contact of this type. Optional.", example = "true")
    private Boolean mandatory;

    @Schema(description = "Display order. Optional. Zero or greater.", example = "1")
    private Integer displayOrder;

    @Schema(description = "Status. Optional. Allowed values: ACTIVE, INACTIVE.", example = "ACTIVE")
    private String status;
}
