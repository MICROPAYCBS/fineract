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
package com.micropay.fineract.privacy.mask;

/**
 * A request for clients' personal data.
 *
 * @param kind
 *            how the response is masked
 * @param item
 *            what is recorded in the access log
 * @param clientId
 *            the client, when the path names one (null for client lists, external ids and reports)
 * @param subjectId
 *            for data tables, the table name; for client identifier documents, the identifier id; for reports, the
 *            report name
 * @param blocked
 *            the response is withheld (photo, document files) from users who may not see the client's data
 */
public record PrivacyTarget(Kind kind, PrivacyItem item, Long clientId, String subjectId, boolean blocked) {

    public enum Kind {
        /** One client's data; masked by field name. */
        CLIENT,
        /** A page or list of clients: each one is masked unless the user may see it. */
        CLIENT_LIST,
        /** A data table row or rows of one client: the configured columns are masked. */
        DATATABLE,
        /** A report: columns whose header looks like personal data are masked. */
        REPORT,
        /** Files (photo, documents): withheld rather than masked. */
        FILE
    }
}
