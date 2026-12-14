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
package org.apache.fineract.portfolio.shareaccounts.data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.jersey.serializer.legacy.JsonLocalDateArrayFormat;
import org.apache.fineract.portfolio.paymentdetail.data.PaymentDetailData;

@Getter
@RequiredArgsConstructor
@JsonLocalDateArrayFormat
public class ShareAccountTransactionData implements Serializable {

    private final Long id;

    private final Long accountId;

    private final LocalDate purchasedDate;

    private final Long numberOfShares;

    private final BigDecimal purchasedPrice;

    private final EnumOptionData status;

    private final EnumOptionData type;

    private final BigDecimal amount;

    private final BigDecimal chargeAmount;

    private final BigDecimal amountPaid;

    private final PaymentDetailData paymentDetailData;

    // Micropay: the purchase was paid from the client's linked savings account
    private final Boolean useSavings;

    public ShareAccountTransactionData(final Long id, final Long accountId, final LocalDate purchasedDate, final Long numberOfShares,
            final BigDecimal purchasedPrice, final EnumOptionData status, final EnumOptionData type, final BigDecimal amount,
            final BigDecimal chargeAmount, final BigDecimal amountPaid, final PaymentDetailData paymentDetailData) {
        this(id, accountId, purchasedDate, numberOfShares, purchasedPrice, status, type, amount, chargeAmount, amountPaid,
                paymentDetailData, null);
    }

}
