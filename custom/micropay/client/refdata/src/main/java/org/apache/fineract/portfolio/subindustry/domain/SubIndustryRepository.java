/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.subindustry.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SubIndustryRepository extends JpaRepository<SubIndustry, Long> {

    boolean existsBySubIndustryCode(String subIndustryCode);

    boolean existsBySubIndustryCodeAndIdNot(String subIndustryCode, Long id);
}
