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
package org.apache.fineract.fraud.ubo.data;

import java.math.BigDecimal;

/**
 * A beneficial owner of an organisation customer. Status is ACTIVE or INACTIVE.
 */
public record UboData(Long id, Long clientId, String uboName, BigDecimal ownershipPercentage, Long identificationTypeId,
        String identificationTypeName, String identificationNumber, Long nationalityCountryId, String nationalityCountryName, boolean pep,
        String status, String createdByUsername, String createdOn, String lastModifiedByUsername, String lastModifiedOn) {

    public static final String ACTIVE = "ACTIVE";
    public static final String INACTIVE = "INACTIVE";

    public boolean isActive() {
        return ACTIVE.equals(status);
    }
}
