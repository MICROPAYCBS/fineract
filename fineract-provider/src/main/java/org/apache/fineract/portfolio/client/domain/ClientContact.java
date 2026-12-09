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
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

@Entity
@Table(name = "m_client_contact")
@Getter
@Setter
@NoArgsConstructor
public class ClientContact extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @ManyToOne(optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Column(name = "contact_type_id", nullable = false)
    private Long contactTypeId;

    @Column(name = "contact_value", length = 255, nullable = false)
    private String contactValue;

    @Column(name = "is_primary", length = 1, nullable = false)
    private String isPrimary = "N";

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public boolean isPrimaryContact() {
        return "Y".equalsIgnoreCase(this.isPrimary);
    }

    public void setPrimary(final Boolean primary) {
        this.isPrimary = Boolean.TRUE.equals(primary) ? "Y" : "N";
    }
}
