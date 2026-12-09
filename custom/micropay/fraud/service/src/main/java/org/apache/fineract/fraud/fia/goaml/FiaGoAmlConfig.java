/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.goaml;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Builds the goAML settings from configuration. The defaults are placeholders (see micropay-fraud.properties).
 */
@Configuration
public class FiaGoAmlConfig {

    private static final String P = "fineract.module.fraud.fia.goaml.";

    @Bean
    public FiaGoAmlSettings fiaGoAmlSettings(@Value("${" + P + "rentity-id:TO-BE-CONFIRMED}") String rentityId,
            @Value("${" + P + "rentity-branch:}") String rentityBranch, @Value("${" + P + "submission-code:E}") String submissionCode,
            @Value("${" + P + "report-code.str:STR}") String strReportCode,
            @Value("${" + P + "report-code.lctr:LCTR}") String lctrReportCode,
            @Value("${fineract.module.fraud.fia.local-currency:UGX}") String localCurrency,
            @Value("${" + P + "institution-name:Micropay}") String institutionName,
            @Value("${" + P + "institution-code:}") String institutionCode, @Value("${" + P + "funds-code.cash:K}") String fundsCodeCash,
            @Value("${" + P + "funds-code.other:A}") String fundsCodeOther, @Value("${" + P + "transmode.cash:CASH}") String transmodeCash,
            @Value("${" + P + "transmode.other:TRANSFER}") String transmodeOther,
            @Value("${" + P + "default-indicator:}") String defaultIndicator,
            @Value("${" + P
                    + "identifier-types:National ID=NID;Id=NID;Passport=PASSPORT;Drivers License=DL;Any Other Id Type=OTHER}") String identifierTypes,
            @Value("${" + P + "genders:Male=M;Female=F}") String genders,
            @Value("${" + P + "country-codes:Democratic Republic of Congo=CD;DR Congo=CD;Ivory Coast=CI}") String countryCodes,
            @Value("${" + P + "indicators:}") String indicators, @Value("${" + P + "xsd-path:}") String xsdPath) {
        return new FiaGoAmlSettings(rentityId.trim(), rentityBranch.trim(), submissionCode.trim(), strReportCode.trim(),
                lctrReportCode.trim(), localCurrency.trim().toUpperCase(java.util.Locale.ROOT), institutionName.trim(),
                institutionCode.trim(), fundsCodeCash.trim(), fundsCodeOther.trim(), transmodeCash.trim(), transmodeOther.trim(),
                defaultIndicator.trim(), FiaGoAmlSettings.parseMap(identifierTypes), FiaGoAmlSettings.parseMap(genders),
                FiaGoAmlSettings.parseMap(countryCodes), FiaGoAmlSettings.parseMap(indicators), xsdPath.trim());
    }
}
