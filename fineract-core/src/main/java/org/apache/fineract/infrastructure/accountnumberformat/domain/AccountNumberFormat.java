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
package org.apache.fineract.infrastructure.accountnumberformat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatEnumerations.AccountNumberPrefixType;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberFormatConstants;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

@Entity
@Table(name = AccountNumberFormatConstants.ACCOUNT_NUMBER_FORMAT_TABLE_NAME, uniqueConstraints = { @UniqueConstraint(columnNames = {
        AccountNumberFormatConstants.ACCOUNT_TYPE_ENUM_COLUMN_NAME }, name = AccountNumberFormatConstants.ACCOUNT_TYPE_UNIQUE_CONSTRAINT_NAME) })
public class AccountNumberFormat extends AbstractPersistableCustom<Long> {

    @Column(name = AccountNumberFormatConstants.ACCOUNT_TYPE_ENUM_COLUMN_NAME, nullable = false)
    private Integer accountTypeEnum;

    @Column(name = AccountNumberFormatConstants.PREFIX_TYPE_ENUM_COLUMN_NAME, nullable = true)
    private Integer prefixEnum;

    @Column(name = AccountNumberFormatConstants.PREFIX_CHARACTER_COLUMN_NAME, nullable = true)
    private String prefixCharacter;

    @Column(name = AccountNumberFormatConstants.FORMAT_PATTERN_COLUMN_NAME, nullable = true)
    private String formatPattern;

    @Column(name = AccountNumberFormatConstants.SEQUENCE_SCOPE_ENUM_COLUMN_NAME, nullable = true)
    private Integer sequenceScopeEnum;

    @Column(name = AccountNumberFormatConstants.CHECK_DIGIT_ALGORITHM_ENUM_COLUMN_NAME, nullable = true)
    private Integer checkDigitAlgorithmEnum;

    @Column(name = AccountNumberFormatConstants.STRUCTURED_ENABLED_COLUMN_NAME, nullable = false)
    private Boolean structuredEnabled = Boolean.FALSE;

    protected AccountNumberFormat() {
        //
    }

    public AccountNumberFormat(EntityAccountType entityAccountType, AccountNumberPrefixType prefixType, String prefixCharacter) {
        this.accountTypeEnum = entityAccountType.getValue();
        if (prefixType != null) {
            this.prefixEnum = prefixType.getValue();
        }
        this.prefixCharacter = prefixCharacter;
    }

    public Integer getAccountTypeEnum() {
        return this.accountTypeEnum;
    }

    public String getPrefixCharacter() {
        return this.prefixCharacter;
    }

    public EntityAccountType getAccountType() {
        return EntityAccountType.fromInt(this.accountTypeEnum);
    }

    private void setAccountTypeEnum(Integer accountTypeEnum) {
        this.accountTypeEnum = accountTypeEnum;
    }

    public void setAccountType(EntityAccountType entityAccountType) {
        setAccountTypeEnum(entityAccountType.getValue());
    }

    public Integer getPrefixEnum() {
        return this.prefixEnum;
    }

    private void setPrefixEnum(Integer prefixEnum) {
        this.prefixEnum = prefixEnum;
    }

    public void setPrefix(AccountNumberPrefixType accountNumberPrefixType) {
        setPrefixEnum(accountNumberPrefixType != null ? accountNumberPrefixType.getValue() : null);
    }

    public void setPrefixCharacter(String prefixCharacter) {
        this.prefixCharacter = prefixCharacter;
    }

    public String getFormatPattern() {
        return this.formatPattern;
    }

    public void setFormatPattern(String formatPattern) {
        this.formatPattern = formatPattern;
    }

    public Integer getSequenceScopeEnum() {
        return this.sequenceScopeEnum;
    }

    public AccountNumberSequenceScope getSequenceScope() {
        return AccountNumberSequenceScope.fromInt(this.sequenceScopeEnum);
    }

    public void setSequenceScope(AccountNumberSequenceScope sequenceScope) {
        this.sequenceScopeEnum = sequenceScope != null ? sequenceScope.getValue() : null;
    }

    public Integer getCheckDigitAlgorithmEnum() {
        return this.checkDigitAlgorithmEnum;
    }

    public CheckDigitAlgorithm getCheckDigitAlgorithm() {
        return CheckDigitAlgorithm.fromInt(this.checkDigitAlgorithmEnum);
    }

    public void setCheckDigitAlgorithm(CheckDigitAlgorithm checkDigitAlgorithm) {
        this.checkDigitAlgorithmEnum = checkDigitAlgorithm != null ? checkDigitAlgorithm.getValue() : CheckDigitAlgorithm.NONE.getValue();
    }

    public Boolean getStructuredEnabled() {
        return this.structuredEnabled;
    }

    public void setStructuredEnabled(Boolean structuredEnabled) {
        this.structuredEnabled = structuredEnabled;
    }

    public boolean isStructuredRuleActive() {
        return Boolean.TRUE.equals(this.structuredEnabled) && this.formatPattern != null && !this.formatPattern.isBlank();
    }
}
