/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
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
