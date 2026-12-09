/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */

package org.apache.fineract.portfolio.client.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ClientIncomeSourceRepository
        extends JpaRepository<ClientIncomeSource, Long>, JpaSpecificationExecutor<ClientIncomeSource> {

    boolean existsByClient_Id(Long clientId);

    List<ClientIncomeSource> findByClient_IdAndIsPrimarySource(Long clientId, String isPrimarySource);
}
