/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/**
 * Request bodies of market prices and expected credit loss parameters, for the OpenAPI document only. The fields mirror
 * what {@code TreasuryHoldingDataValidator} reads.
 */
final class TreasuryHoldingApiResourceSwagger {

    private TreasuryHoldingApiResourceSwagger() {}

    @Schema(description = "PostTreasuryPricesRequest")
    public static final class PostTreasuryPricesRequest {

        private PostTreasuryPricesRequest() {}

        @Schema(example = "UG0000001234", description = "One price: required; the ISIN or the deal's external reference. Not with prices")
        public String instrumentId;
        @Schema(example = "2026-10-16", description = "One price: required. Not with prices")
        public String priceDate;
        @Schema(example = "98.75", description = "One price: cleanPrice and/or yield is required; above 0, at most 1000. Not with prices")
        public BigDecimal cleanPrice;
        @Schema(example = "12.4", description = "One price: percent, above 0, at most 100. Not with prices")
        public BigDecimal yield;
        @Schema(example = "MANUAL", description = "One price: MANUAL (default), BOU_AUCTION, BOU_SECONDARY or OTHER. Not with prices")
        public String source;
        @Schema(description = "Several prices (1 to 500) instead of the top-level fields")
        public List<PostTreasuryPricesRequestPrice> prices;
        @Schema(example = "yyyy-MM-dd", description = "Pattern of the price dates; ISO when not sent")
        public String dateFormat;
        @Schema(example = "en")
        public String locale;
    }

    @Schema(description = "PostTreasuryPricesRequestPrice")
    public static final class PostTreasuryPricesRequestPrice {

        private PostTreasuryPricesRequestPrice() {}

        @Schema(example = "UG0000001234", description = "Required; the ISIN or the deal's external reference")
        public String instrumentId;
        @Schema(example = "2026-10-16", description = "Required; in the request's dateFormat")
        public String priceDate;
        @Schema(example = "98.75", description = "cleanPrice and/or yield is required; above 0, at most 1000")
        public BigDecimal cleanPrice;
        @Schema(example = "12.4", description = "Percent, above 0, at most 100")
        public BigDecimal yield;
        @Schema(example = "BOU_AUCTION", description = "MANUAL (default), BOU_AUCTION, BOU_SECONDARY or OTHER")
        public String source;
    }

    @Schema(description = "PutTreasuryEclParametersRequest")
    public static final class PutTreasuryEclParametersRequest {

        private PutTreasuryEclParametersRequest() {}

        @Schema(example = "DEFAULT", description = "Required; a counterparty rating, or DEFAULT")
        public String ratingCode;
        @Schema(example = "1", description = "Required, 1 to 3")
        public Integer stage;
        @Schema(example = "0.5", description = "Required; 12-month probability of default, percent (0 to 100)")
        public BigDecimal pd12Month;
        @Schema(example = "2.0", description = "Required; lifetime probability of default, percent (0 to 100), not below pd12Month")
        public BigDecimal pdLifetime;
        @Schema(example = "45", description = "Required; loss given default, percent (0 to 100)")
        public BigDecimal lgd;
        @Schema(example = "en")
        public String locale;
    }
}
