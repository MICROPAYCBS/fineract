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
        for (String pair : value.split("[;,]")) {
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
