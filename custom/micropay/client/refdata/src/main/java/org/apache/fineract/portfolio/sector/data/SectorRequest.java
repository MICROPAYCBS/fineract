/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.sector.data;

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
public class SectorRequest implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "Unique sector code, up to 20 characters. Required on create.", example = "AGR")
    private String sectorCode;
    @Schema(description = "Sector name, up to 100 characters. Required on create.", example = "Agriculture")
    private String sectorName;
    @Schema(description = "Up to 255 characters.", example = "Crop and livestock farming")
    private String description;
    @Schema(description = "Id of the parent sector. Optional.", example = "1")
    private Long parentId;
    @Schema(description = "Free text, up to 20 characters.", example = "MEDIUM")
    private String riskLevel;
    @Schema(description = "Regulator's code for the sector, up to 20 characters.", example = "A01")
    private String regulatoryCode;
    @Schema(description = "ACTIVE or INACTIVE.", allowableValues = { "ACTIVE", "INACTIVE" }, example = "ACTIVE")
    private String status;
}
