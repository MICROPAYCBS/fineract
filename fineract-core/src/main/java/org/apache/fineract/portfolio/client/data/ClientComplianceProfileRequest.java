/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */

package org.apache.fineract.portfolio.client.data;

import io.swagger.v3.oas.annotations.media.Schema;
import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Client compliance profile update request")
public class ClientComplianceProfileRequest implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "Whether the client has accounts at other banks. When true, otherBankAccounts must contain one or two accounts.", example = "false")
    private Boolean hasOtherBankAccounts;

    @Schema(description = "Whether the client is a politically exposed person. When true, pepPosition is required.", example = "false")
    private Boolean isPep;

    @Schema(description = "PEP position. Optional unless isPep is true, in which case it is required. Maximum length 200.", example = "Minister", maxLength = 200)
    private String pepPosition;

    @Schema(description = "Name of a PEP relative. Optional. Maximum length 200.", example = "Jane Doe", maxLength = 200)
    private String pepRelativeName;

    @Schema(description = "Whether the client is a United States citizen or resident.", example = "false")
    private Boolean usCitizenOrResident;

    @Schema(description = "Whether the client is FATCA registered. When true, fatcaRegistrationNo is required.", example = "false")
    private Boolean fatcaRegistered;

    @Schema(description = "FATCA registration number. Optional unless fatcaRegistered is true, in which case it is required. Maximum length 100.", example = "FATCA-10001", maxLength = 100)
    private String fatcaRegistrationNo;

    @Schema(description = "Deposit protection fund alternative bank name. Optional. Maximum length 200.", example = "Example Bank", maxLength = 200)
    private String dpfAlternativeBankName;

    @Schema(description = "Deposit protection fund alternative account number. Optional. Maximum length 50.", example = "0012345678", maxLength = 50)
    private String dpfAlternativeAccountNumber;

    @Schema(description = "Other bank accounts. Required, with one or two entries, when hasOtherBankAccounts is true. Blank entries are ignored.", example = "[{\"bankName\":\"Example Bank\",\"accountNumber\":\"0012345678\",\"displayOrder\":1}]")
    private List<ClientOtherBankAccountRequest> otherBankAccounts;

    @Schema(description = "Optional locale accepted with this request.", example = "en")
    private String locale;
}
