/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.office.data;

import java.io.Serializable;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class OfficeBranchProfileData implements Serializable {

    private final String officeCode;
    private final String branchType;
    private final String regionCode;
    private final String address;
    private final String city;
    private final String countryCode;
    private final String phoneNo;
    private final String emailAddress;
    private final Long managerStaffId;
    private final String managerStaffName;
    private final String swiftCode;
    private final String latitude;
    private final String longitude;
    private final BigDecimal cashLimit;
    private final String workingHours;
    private final String status;
}
