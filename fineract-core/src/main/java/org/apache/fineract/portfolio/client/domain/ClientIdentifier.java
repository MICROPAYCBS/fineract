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
/*
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

@Entity
@Table(name = "m_client_identifier", uniqueConstraints = {
        @UniqueConstraint(columnNames = { "document_type_id", "document_key" }, name = "unique_identifier_key"),
        @UniqueConstraint(columnNames = { "client_id", "document_key", "active" }, name = "unique_active_client_identifier") })
public class ClientIdentifier extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @ManyToOne
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @ManyToOne
    @JoinColumn(name = "document_type_id", nullable = false)
    private CodeValue documentType;

    @Column(name = "document_key", length = 1000)
    private String documentKey;

    @Column(name = "status", nullable = false)
    private Integer status;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "issuance_date")
    private LocalDate issuanceDate;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "active")
    private Integer active;

    public static ClientIdentifier fromJson(final Client client, final CodeValue documentType, final JsonCommand command) {
        final String documentKey = command.stringValueOfParameterNamed("documentKey");
        final String description = command.stringValueOfParameterNamed("description");
        final String status = command.stringValueOfParameterNamed("status");
        final LocalDate issuanceDate = command.localDateValueOfParameterNamed("issuanceDate");
        final LocalDate expiryDate = command.localDateValueOfParameterNamed("expiryDate");
        return new ClientIdentifier(client, documentType, documentKey, status, description, issuanceDate, expiryDate);
    }

    public static ClientIdentifier create(final Client client, final CodeValue documentType, final String documentKey, final String status,
            final String description) {
        return new ClientIdentifier(client, documentType, documentKey, status, description, null, null);
    }

    protected ClientIdentifier() {
        //
    }

    private ClientIdentifier(final Client client, final CodeValue documentType, final String documentKey, final String statusName,
            final String description, final LocalDate issuanceDate, final LocalDate expiryDate) {
        this.client = client;
        this.documentType = documentType;
        this.documentKey = StringUtils.defaultIfEmpty(documentKey, null);
        this.description = StringUtils.defaultIfEmpty(description, null);
        this.issuanceDate = issuanceDate;
        this.expiryDate = expiryDate;
        // Standalone create turns a missing status into "" via stringValueOfParameterNamed; nested create passes null.
        if (StringUtils.isBlank(statusName)) {
            throw new IllegalStateException("Client identifier status must be validated before the entity is built");
        }
        ClientIdentifierStatus statusEnum = ClientIdentifierStatus.valueOf(statusName.trim().toUpperCase(Locale.ROOT));
        this.active = null;
        if (statusEnum.isActive()) {
            this.active = statusEnum.getValue();
        }
        this.status = statusEnum.getValue();
    }

    public void update(final CodeValue documentType) {
        this.documentType = documentType;
    }

    public Map<String, Object> update(final JsonCommand command) {

        final Map<String, Object> actualChanges = new LinkedHashMap<>(7);

        final String documentTypeIdParamName = "documentTypeId";
        if (command.isChangeInLongParameterNamed(documentTypeIdParamName, this.documentType.getId())) {
            final Long newValue = command.longValueOfParameterNamed(documentTypeIdParamName);
            actualChanges.put(documentTypeIdParamName, newValue);
        }

        final String documentKeyParamName = "documentKey";
        if (command.isChangeInStringParameterNamed(documentKeyParamName, this.documentKey)) {
            final String newValue = command.stringValueOfParameterNamed(documentKeyParamName);
            actualChanges.put(documentKeyParamName, newValue);
            this.documentKey = StringUtils.defaultIfEmpty(newValue, null);
        }

        final String descriptionParamName = "description";
        if (command.isChangeInStringParameterNamed(descriptionParamName, this.description)) {
            final String newValue = command.stringValueOfParameterNamed(descriptionParamName);
            actualChanges.put(descriptionParamName, newValue);
            this.description = StringUtils.defaultIfEmpty(newValue, null);
        }

        final String statusParamName = "status";
        final String newValue = command.stringValueOfParameterNamedAllowingNull(statusParamName);
        if (StringUtils.isNotBlank(newValue)) {
            final ClientIdentifierStatus newStatus = ClientIdentifierStatus.valueOf(newValue.trim().toUpperCase(Locale.ROOT));
            if (!newStatus.getValue().equals(this.status)) {
                actualChanges.put(statusParamName, newStatus);
                this.status = newStatus.getValue();
                this.active = newStatus.isActive() ? newStatus.getValue() : null;
            }
        }

        final String issuanceDateParamName = "issuanceDate";
        if (command.isChangeInLocalDateParameterNamed(issuanceDateParamName, this.issuanceDate)) {
            final LocalDate newIssuanceDate = command.localDateValueOfParameterNamed(issuanceDateParamName);
            actualChanges.put(issuanceDateParamName, newIssuanceDate);
            this.issuanceDate = newIssuanceDate;
        }

        final String expiryDateParamName = "expiryDate";
        if (command.isChangeInLocalDateParameterNamed(expiryDateParamName, this.expiryDate)) {
            final LocalDate newExpiryDate = command.localDateValueOfParameterNamed(expiryDateParamName);
            actualChanges.put(expiryDateParamName, newExpiryDate);
            this.expiryDate = newExpiryDate;
        }

        return actualChanges;
    }

    public String documentKey() {
        return this.documentKey;
    }

    public Long documentTypeId() {
        return this.documentType.getId();
    }
}
