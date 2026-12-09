/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.accountnumberformat.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

public class OfficeCodeRequiredForAccountNumberException extends AbstractPlatformDomainRuleException {

    public OfficeCodeRequiredForAccountNumberException(final Long officeId) {
        super("error.msg.account.number.office.code.required",
                "Office code must be configured on office `" + officeId + "` before generating structured account numbers.", officeId);
    }
}
