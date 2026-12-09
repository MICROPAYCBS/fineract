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

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

@Entity
@Table(name = "m_contact_type")
@Getter
@Setter
@NoArgsConstructor
public class ContactType extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "type_code", length = 20, nullable = false, unique = true)
    private String typeCode;

    @Column(name = "type_name", length = 100, nullable = false)
    private String typeName;

    @Column(name = "example", length = 255)
    private String example;

    @Column(name = "validation_regex", length = 500)
    private String validationRegex;

    @Column(name = "mandatory_ind", length = 1, nullable = false)
    private String mandatoryInd = "N";

    @Column(name = "display_order")
    private Integer displayOrder;

    @Column(name = "status", length = 20, nullable = false)
    private String status = "ACTIVE";

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public boolean isMandatory() {
        return "Y".equalsIgnoreCase(this.mandatoryInd);
    }

    public void setMandatory(final Boolean mandatory) {
        this.mandatoryInd = Boolean.TRUE.equals(mandatory) ? "Y" : "N";
    }
}
