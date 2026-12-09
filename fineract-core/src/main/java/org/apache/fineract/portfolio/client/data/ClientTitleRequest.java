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
@Schema(description = "Client title create or update request")
public class ClientTitleRequest implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "Title code. Required on create and when supplied on update. Maximum length 20.", example = "MR", maxLength = 20)
    private String titleCode;

    @Schema(description = "Title name. Required on create and when supplied on update. Maximum length 100.", example = "Mr", maxLength = 100)
    private String titleName;

    @Schema(description = "Gender the title applies to. Optional. Allowed values: 1 (Male), 2 (Female).", example = "1")
    private Integer genderId;

    @Schema(description = "Display order. Optional. Zero or greater.", example = "1")
    private Integer displayOrder;

    @Schema(description = "Status. Optional. Allowed values: ACTIVE, INACTIVE.", example = "ACTIVE")
    private String status;
}
