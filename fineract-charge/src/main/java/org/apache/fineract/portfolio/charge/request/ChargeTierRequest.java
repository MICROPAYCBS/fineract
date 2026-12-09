/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.charge.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

@Data
@NoArgsConstructor
@Accessors(chain = true)
public class ChargeTierRequest implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "Inclusive lower bound of the band", example = "0.00")
    private BigDecimal amountRangeFrom;
    /** Exclusive upper bound; null/omitted = open-ended. */
    @Schema(description = "Exclusive upper bound. Omit on the last open-ended tier.", example = "1000.00")
    private BigDecimal amountRangeTo;
    @Schema(description = "Charge amount for this band", example = "10.00")
    private BigDecimal amount;
}
