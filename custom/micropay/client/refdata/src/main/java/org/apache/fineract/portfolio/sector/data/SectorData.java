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
public class SectorData implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "Sector id", example = "1")
    private Long id;
    @Schema(description = "Unique sector code", example = "AGR")
    private String sectorCode;
    @Schema(description = "Sector name", example = "Agriculture")
    private String sectorName;
    @Schema(description = "Description")
    private String description;
    @Schema(description = "Id of the parent sector", example = "1")
    private Long parentId;
    @Schema(description = "Name of the parent sector")
    private String parentSectorName;
    @Schema(description = "Free-text risk level", example = "MEDIUM")
    private String riskLevel;
    @Schema(description = "Regulator's code for the sector", example = "A01")
    private String regulatoryCode;
    @Schema(description = "ACTIVE or INACTIVE", example = "ACTIVE")
    private String status;
}
