/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.teller.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CashLegalTenderLineRepository extends JpaRepository<CashLegalTenderLine, Long> {

    @Query("select line from CashLegalTenderLine line join fetch line.legalTender lt "
            + "where line.sourceType = :sourceType and line.sourceId in :sourceIds order by lt.displayOrder asc")
    List<CashLegalTenderLine> findBySourceTypeAndSourceIds(@Param("sourceType") Integer sourceType,
            @Param("sourceIds") Collection<Long> sourceIds);

    @Query("SELECT CASE WHEN COUNT(line) > 0 THEN TRUE ELSE FALSE END FROM CashLegalTenderLine line WHERE line.legalTender.id = :legalTenderId")
    boolean existsByLegalTenderId(@Param("legalTenderId") Long legalTenderId);
}
