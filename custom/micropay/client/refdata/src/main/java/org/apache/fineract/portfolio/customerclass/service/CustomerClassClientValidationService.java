/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.customerclass.service;

import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.customerclass.domain.CustomerClass;

public interface CustomerClassClientValidationService {

    /**
     * Validates that a client may be assigned the given customer class (legal form, age when configured, restriction,
     * blacklist).
     */
    void validateAssignment(CustomerClass customerClass, Client client);

    /**
     * Validates that the client may leave their current class when {@code newCustomerClass} is assigned.
     */
    void validateReclassification(CustomerClass currentCustomerClass, CustomerClass newCustomerClass);

    /**
     * Validates KYC readiness (photo, signature, documents, compliance) before client activation.
     */
    void validateReadinessForActivation(CustomerClass customerClass, Client client);
}
