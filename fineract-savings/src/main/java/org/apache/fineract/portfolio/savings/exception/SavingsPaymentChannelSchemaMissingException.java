/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.savings.exception;

import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;

/**
 * Thrown when savings payment channel tables have not been created on the tenant database.
 */
public class SavingsPaymentChannelSchemaMissingException extends PlatformDataIntegrityException {

    public static final String MESSAGE = "Savings payment channels are not available because the table "
            + "m_savings_account_payment_channel does not exist. Apply the savings payment channel database migration and try again.";

    public SavingsPaymentChannelSchemaMissingException(final Throwable cause) {
        super("error.msg.savings.payment.channel.schema.missing", MESSAGE, cause);
    }
}
