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

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The codes the goAML XML carries, from configuration (fineract.module.fraud.fia.goaml.*). Every default is a
 * placeholder until compliance provides FIA's reporting-entity id, schema and code lists.
 *
 * @param rentityId
 *            our reporting-entity id at the FIA
 * @param rentityBranch
 *            branch to report; blank means the customer's office
 * @param submissionCode
 *            how the report is sent (E: electronically)
 * @param strReportCode
 *            report code of a suspicious transaction report
 * @param lctrReportCode
 *            report code of a large cash transaction report
 * @param localCurrency
 *            the local currency code, in which amount_local is given
 * @param institutionName
 *            our name on account details
 * @param institutionCode
 *            our SWIFT/BIC or FIA institution code on account details; may be blank
 * @param fundsCodeCash
 *            funds type of a cash transaction
 * @param fundsCodeOther
 *            funds type of any other transaction (transfer, mobile money, cheque)
 * @param transmodeCash
 *            transaction mode of a cash transaction
 * @param transmodeOther
 *            transaction mode of any other transaction
 * @param defaultIndicator
 *            indicator always added to an STR; blank for none
 * @param identifierTypes
 *            our identity document type names (Customer Identifier code values) to FIA identification types
 * @param genders
 *            our gender names to FIA gender codes
 * @param countryCodes
 *            our country names (COUNTRY code values) to ISO 3166 alpha-2 codes, for names Java does not know
 * @param indicators
 *            fraud engine reason codes to FIA indicator codes; unmapped reasons are left out
 * @param xsdPath
 *            the FIA goAML schema file; when set, the XML is checked against it before a report is approved
 */
public record FiaGoAmlSettings(String rentityId, String rentityBranch, String submissionCode, String strReportCode, String lctrReportCode,
        String localCurrency, String institutionName, String institutionCode, String fundsCodeCash, String fundsCodeOther,
        String transmodeCash, String transmodeOther, String defaultIndicator, Map<String, String> identifierTypes,
        Map<String, String> genders, Map<String, String> countryCodes, Map<String, String> indicators, String xsdPath) {

    /** Parses "Name=CODE;Other name=CODE2" (also comma separated) into a case-insensitive lookup map. */
    public static Map<String, String> parseMap(String value) {
        final Map<String, String> map = new LinkedHashMap<>();
        if (value == null || value.isBlank()) {
            return map;
        }
        for (String pair : value.split("[;,]", -1)) {
            final int eq = pair.indexOf('=');
            if (eq > 0) {
                final String key = pair.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                final String code = pair.substring(eq + 1).trim();
                if (!key.isEmpty() && !code.isEmpty()) {
                    map.put(key, code);
                }
            }
        }
        return map;
    }

    /** The code of a name in a map built by {@link #parseMap}, or null. */
    public static String lookup(Map<String, String> map, String name) {
        return name == null || map == null ? null : map.get(name.trim().toLowerCase(Locale.ROOT));
    }
}
