/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

/**
 * A {@link RuntimeException} thrown when attempting to submit a client that is not in Draft status.
 */
public class ClientMustBeDraftToBeSubmittedException extends AbstractPlatformDomainRuleException {

    public ClientMustBeDraftToBeSubmittedException(final Long id) {
        super("error.msg.clients.must.be.draft.to.submit",
                "Client with identifier " + id + " cannot be submitted as it is not in Draft state.", id);
    }
}
