/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.teller.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformResourceNotFoundException;

@SuppressWarnings("serial")
public class LegalTenderNotFoundException extends AbstractPlatformResourceNotFoundException {

    public LegalTenderNotFoundException(final Long legalTenderId) {
        super("error.msg.legal.tender.not.found", "Legal tender with identifier `" + legalTenderId + "` does not exist.", legalTenderId);
    }
}
