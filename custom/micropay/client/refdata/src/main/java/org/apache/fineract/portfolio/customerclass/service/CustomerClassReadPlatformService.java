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

import java.util.List;
import org.apache.fineract.portfolio.customerclass.data.CustomerClassData;
import org.apache.fineract.portfolio.customerclass.data.CustomerClassTemplateData;

public interface CustomerClassReadPlatformService {

    List<CustomerClassData> retrieveAll();

    CustomerClassData retrieveOne(Long customerClassId);

    CustomerClassTemplateData retrieveTemplate();

    List<CustomerClassData> retrieveActiveForClientDropdown();
}
