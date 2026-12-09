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
/*
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.charge.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.Set;

/**
 * Created by Chirag Gupta on 12/01/17.
 */
final class ChargesApiResourceSwagger {

    @Schema(description = "GetChargesResponse")
    public static final class GetChargesResponse {

        private GetChargesResponse() {}

        static final class GetChargesCurrencyResponse {

            @Schema(example = "USD")
            public String code;
            @Schema(example = "US Dollar")
            public String name;
            @Schema(example = "2")
            public Integer decimalPlaces;
            @Schema(example = "$")
            public String displaySymbol;
            @Schema(example = "currency.USD")
            public String nameCode;
            @Schema(example = "US Dollar ($)")
            public String displayLabel;
        }

        static final class GetChargesTimeTypeResponse {

            private GetChargesTimeTypeResponse() {}

            @Schema(example = "1")
            public Long id;
            @Schema(example = "chargeTimeType.disbursement")
            public String code;
            @Schema(example = "Disbursement")
            public String description;
        }

        static final class GetChargesAppliesToResponse {

            private GetChargesAppliesToResponse() {}

            @Schema(example = "1")
            public Long id;
            @Schema(example = "chargeAppliesTo.loan")
            public String code;
            @Schema(example = "Loan")
            public String description;
        }

        static final class GetChargesCalculationTypeResponse {

            private GetChargesCalculationTypeResponse() {}

            @Schema(example = "1")
            public Long id;
            @Schema(example = "chargeCalculationType.flat")
            public String code;
            @Schema(example = "Flat")
            public String description;
        }

        static final class GetChargesPaymentModeResponse {

            private GetChargesPaymentModeResponse() {}

            @Schema(example = "1")
            public Long id;
            @Schema(example = "chargepaymentmode.accounttransfer")
            public String code;
            @Schema(example = "Account Transfer")
            public String description;
        }

        static final class GetChargesFeeFrequencyResponse {

            private GetChargesFeeFrequencyResponse() {}

            @Schema(example = "2")
            public Long id;
            @Schema(example = "periodFrequencyType.months")
            public String code;
            @Schema(example = "Monthly")
            public String value;
        }

        static final class GetChargesTaxGroup {

            private GetChargesTaxGroup() {}

            @Schema(example = "1")
            public Long id;
            @Schema(example = "tax")
            public String name;
        }

        @Schema(example = "1")
        public Long id;
        @Schema(example = "Loan Service fee")
        public String name;
        @Schema(example = "true")
        public boolean active;
        @Schema(example = "false")
        public boolean penalty;
        public GetChargesCurrencyResponse currency;
        @Schema(example = "230.56")
        public Double amount;
        public GetChargesTimeTypeResponse chargeTimeType;
        public GetChargesAppliesToResponse chargeAppliesTo;
        public GetChargesCalculationTypeResponse chargeCalculationType;
        public GetChargesPaymentModeResponse chargePaymentMode;
        public GetChargesFeeFrequencyResponse feeFrequency;
        public BigDecimal minCap;
        public BigDecimal maxCap;
        @Schema(description = "When true, amount is taken from chargeTiers and minCap, maxCap, and amount are not used", example = "false")
        public Boolean useChargeTiers;
        @Schema(description = "Amount bands. amountRangeTo is omitted on the last open-ended tier.")
        public java.util.List<GetChargeTier> chargeTiers;
        public GetChargesTaxGroup taxGroup;

        static final class GetChargeTier {

            private GetChargeTier() {}

            @Schema(example = "1")
            public Long id;
            @Schema(description = "Inclusive lower bound of the band", example = "0.00")
            public java.math.BigDecimal amountRangeFrom;
            @Schema(description = "Exclusive upper bound. Null on the last open-ended tier.", example = "1000.00")
            public java.math.BigDecimal amountRangeTo;
            @Schema(description = "Charge amount for this band", example = "10.00")
            public java.math.BigDecimal amount;
        }
    }

    @Schema(description = "PostChargesRequest")
    public static final class PostChargesRequest {

        private PostChargesRequest() {}

        @Schema(example = "Loan Service fee")
        public String name;
        @Schema(example = "1")
        public Integer chargeAppliesTo;
        @Schema(example = "USD")
        public String currencyCode;
        @Schema(example = "en")
        public String locale;
        @Schema(example = "230.56")
        public Double amount;
        @Schema(example = "1")
        public Integer chargeTimeType;
        @Schema(example = "1")
        public Integer chargeCalculationType;
        @Schema(example = "1")
        public Integer chargePaymentMode;
        @Schema(example = "true")
        public boolean active;
        @Schema(example = "dd MMMM")
        public String monthDayFormat;
        @Schema(example = "false")
        public boolean penalty;
        @Schema(example = "23.43")
        public BigDecimal minCap;
        @Schema(example = "45.56")
        public BigDecimal maxCap;
        @Schema(description = "When true, chargeTiers is required and amount, minCap, and maxCap must be omitted", example = "false")
        public Boolean useChargeTiers;
        @Schema(description = "Amount bands. Only the last tier may omit amountRangeTo. Requires locale.")
        public java.util.List<PostChargeTier> chargeTiers;
        @Schema(example = "1")
        public Long taxGroupId;
        @Schema(example = "1")
        public Integer freeWithdrawalFrequency;
        @Schema(example = "10")
        public Integer restartCountFrequency;
        @Schema(example = "1")
        public Integer countFrequencyType;
        @Schema(example = "true")
        public boolean enableFreeWithdrawalCharge;

        static final class PostChargeTier {

            private PostChargeTier() {}

            @Schema(description = "Inclusive lower bound", example = "0.00")
            public java.math.BigDecimal amountRangeFrom;
            @Schema(description = "Exclusive upper bound. Omit on the last tier.", example = "1000.00")
            public java.math.BigDecimal amountRangeTo;
            @Schema(description = "Charge amount for this band", example = "10.00")
            public java.math.BigDecimal amount;
        }
    }

    @Schema(description = "PostChargesResponse")
    public static final class PostChargesResponse {

        private PostChargesResponse() {}

        @Schema(example = "1")
        public Long resourceId;
    }

    @Schema(description = "PutChargesChargeIdRequest")
    public static final class PutChargesChargeIdRequest {

        private PutChargesChargeIdRequest() {}

        @Schema(example = "Loan service fee(changed)")
        public String name;
        @Schema(example = "1")
        public Integer chargeAppliesTo;
        @Schema(example = "USD")
        public String currencyCode;
        @Schema(example = "en")
        public String locale;
        @Schema(example = "230.56")
        public Double amount;
        @Schema(example = "1")
        public Integer chargeTimeType;
        @Schema(example = "1")
        public Integer chargeCalculationType;
        @Schema(example = "1")
        public Integer chargePaymentMode;
        @Schema(example = "true")
        public boolean active;
        @Schema(example = "false")
        public boolean penalty;
        @Schema(example = "dd MMMM")
        public String monthDayFormat;
        @Schema(example = "01 March")
        public String feeOnMonthDay;
        @Schema(example = "1")
        public Integer feeInterval;
        @Schema(example = "1")
        public String feeFrequency;
        @Schema(example = "1")
        public Integer freeWithdrawalFrequency;
        @Schema(example = "10")
        public Integer restartCountFrequency;
        @Schema(example = "1")
        public Integer countFrequencyType;
        @Schema(example = "true")
        public boolean enableFreeWithdrawalCharge;
        @Schema(example = "true")
        public boolean enablePaymentType;
        @Schema(example = "1")
        public Long paymentTypeId;
        @Schema(example = "10.0")
        public BigDecimal minCap;
        @Schema(example = "120.0")
        public BigDecimal maxCap;
        @Schema(example = "1")
        public Long taxGroupId;
        @Schema(description = "When true, chargeTiers replaces the amount. When false, chargeTiers must be omitted.", example = "false")
        public Boolean useChargeTiers;
        @Schema(description = "Replacement amount bands. Requires locale.")
        public java.util.List<PostChargesRequest.PostChargeTier> chargeTiers;
    }

    @Schema(description = "PutChargesChargeIdResponse")
    public static final class PutChargesChargeIdResponse {

        private PutChargesChargeIdResponse() {}

        @Schema(example = "1")
        public Long resourceId;
        public PutChargesChargeIdRequest changes;
    }

    @Schema(description = "DeleteChargesChargeIdResponse")
    public static final class DeleteChargesChargeIdResponse {

        private DeleteChargesChargeIdResponse() {}

        @Schema(example = "1")
        public Long resourceId;
    }

    @Schema(description = "GetChargesTemplateResponse")
    public static final class GetChargesTemplateResponse {

        private GetChargesTemplateResponse() {}

        static final class GetChargesTemplateLoanChargeCalculationTypeOptions {

            private GetChargesTemplateLoanChargeCalculationTypeOptions() {}

            @Schema(example = "1")
            public Long id;
            @Schema(example = "chargeCalculationType.flat")
            public String code;
            @Schema(example = "Flat")
            public String description;
        }

        static final class GetChargesTemplateLoanChargeTimeTypeOptions {

            private GetChargesTemplateLoanChargeTimeTypeOptions() {}

            @Schema(example = "2")
            public Long id;
            @Schema(example = "chargeTimeType.specifiedDueDate")
            public String code;
            @Schema(example = "Specified due date")
            public String description;
        }

        static final class GetChargesTemplateFeeFrequencyOptions {

            private GetChargesTemplateFeeFrequencyOptions() {}

            @Schema(example = "0")
            public Long id;
            @Schema(example = "loanTermFrequency.periodFrequencyType.days")
            public String code;
            @Schema(example = "Days")
            public String description;
        }

        @Schema(example = "false")
        public boolean active;
        @Schema(example = "false")
        public boolean penalty;
        public Set<GetChargesResponse.GetChargesCurrencyResponse> currencyOptions;
        public Set<GetChargesResponse.GetChargesCalculationTypeResponse> chargeCalculationTypeOptions;
        public Set<GetChargesResponse.GetChargesAppliesToResponse> chargeAppliesToOptions;
        public Set<GetChargesResponse.GetChargesTimeTypeResponse> chargeTimeTypeOptions;
        public Set<GetChargesResponse.GetChargesPaymentModeResponse> chargePaymentModeOptions;
        public Set<GetChargesTemplateLoanChargeCalculationTypeOptions> loanChargeCalculationTypeOptions;
        public Set<GetChargesTemplateLoanChargeTimeTypeOptions> loanChargeTimeTypeOptions;
        public Set<GetChargesTemplateLoanChargeCalculationTypeOptions> savingsChargeCalculationTypeOptions;
        public Set<GetChargesTemplateLoanChargeTimeTypeOptions> savingsChargeTimeTypeOptions;
        public Set<GetChargesTemplateFeeFrequencyOptions> feeFrequencyOptions;
        public Set<GetChargesResponse.GetChargesTaxGroup> taxGroupOptions;
    }
}
