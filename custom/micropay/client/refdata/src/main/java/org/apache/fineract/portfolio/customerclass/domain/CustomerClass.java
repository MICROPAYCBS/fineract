/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.customerclass.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

@Entity
@Table(name = "m_customer_class")
@Getter
@Setter
@NoArgsConstructor
public class CustomerClass extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Column(name = "class_code", length = 20, nullable = false, unique = true)
    private String classCode;

    @Column(name = "class_name", length = 100, nullable = false)
    private String className;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "legal_form_enum", nullable = false)
    private Integer legalFormEnum = 1;

    @Column(name = "customer_type", length = 20)
    private String customerType;

    @Column(name = "risk_level", length = 20)
    private String riskLevel;

    @Column(name = "kyc_level", length = 20)
    private String kycLevel;

    @Column(name = "loan_eligible", length = 1, nullable = false)
    private String loanEligible = "Y";

    @Column(name = "restriction_id")
    private Long restrictionId;

    @Column(name = "overdraft_allowed", length = 1, nullable = false)
    private String overdraftAllowed = "N";

    @Column(name = "enhanced_due_diligence", length = 1, nullable = false)
    private String enhancedDueDiligence = "N";

    @Column(name = "reclassification_allowed", length = 1, nullable = false)
    private String reclassificationAllowed = "Y";

    @Column(name = "min_age")
    private Integer minAge;

    @Column(name = "max_age")
    private Integer maxAge;

    @Column(name = "enforce_cust_photo", length = 1, nullable = false)
    private String enforceCustPhoto = "Y";

    @Column(name = "enforce_cust_signature", length = 1, nullable = false)
    private String enforceCustSignature = "Y";

    @Column(name = "enforce_cust_document", length = 1, nullable = false)
    private String enforceCustDocument = "Y";

    @Column(name = "auto_create_account", length = 1, nullable = false)
    private String autoCreateAccount = "N";

    @Column(name = "status", length = 20, nullable = false)
    private String status = "ACTIVE";

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
