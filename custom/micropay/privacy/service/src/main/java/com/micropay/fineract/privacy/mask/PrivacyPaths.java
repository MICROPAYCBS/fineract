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

import com.micropay.fineract.privacy.mask.PrivacyTarget.Kind;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognises the API paths that carry clients' personal data. Paths are those of the Fineract API below /api, with or
 * without a leading slash (e.g. v1/clients/12/identifiers).
 */
public final class PrivacyPaths {

    private static final Pattern CLIENT_LIST = Pattern.compile("^/?v1/clients/?$");
    private static final Pattern CLIENT_EXTERNAL = Pattern.compile("^/?v1/clients/external-id/[^/]+/?$");
    private static final Pattern CLIENT = Pattern.compile("^/?v1/clients/(\\d+)(?:/([a-z]+)(?:/(\\d+))?(?:/([a-z]+))?)?/?$");
    private static final Pattern ADDRESSES = Pattern.compile("^/?v1/client/(\\d+)/addresses(?:/.*)?$");
    private static final Pattern IDENTIFIER_DOCUMENTS = Pattern
            .compile("^/?v1/client_identifiers/(\\d+)/documents(?:/(\\d+)/attachment)?/?$");
    private static final Pattern DATATABLE = Pattern.compile("^/?v1/datatables/([^/]+)/(\\d+)(?:/\\d+)?/?$");
    private static final Pattern REPORT = Pattern.compile("^/?v1/runreports/([^/]+)/?$");

    private PrivacyPaths() {}

    /**
     * The personal data a GET request reads, or null when it reads none. Data table paths are returned for every table:
     * the caller checks that the table belongs to clients.
     */
    public static PrivacyTarget forRead(String path) {
        if (path == null) {
            return null;
        }
        if (CLIENT_LIST.matcher(path).matches()) {
            return new PrivacyTarget(Kind.CLIENT_LIST, PrivacyItem.PROFILE, null, null, false);
        }
        if (CLIENT_EXTERNAL.matcher(path).matches()) {
            return new PrivacyTarget(Kind.CLIENT, PrivacyItem.PROFILE, null, null, false);
        }
        Matcher m = CLIENT.matcher(path);
        if (m.matches()) {
            return clientPath(Long.valueOf(m.group(1)), m.group(2), m.group(3), m.group(4));
        }
        m = ADDRESSES.matcher(path);
        if (m.matches()) {
            return new PrivacyTarget(Kind.CLIENT, PrivacyItem.ADDRESSES, Long.valueOf(m.group(1)), null, false);
        }
        m = IDENTIFIER_DOCUMENTS.matcher(path);
        if (m.matches()) {
            return new PrivacyTarget(Kind.FILE, PrivacyItem.DOCUMENTS, null, m.group(1), m.group(2) != null);
        }
        m = DATATABLE.matcher(path);
        if (m.matches()) {
            return new PrivacyTarget(Kind.DATATABLE, PrivacyItem.DATATABLE, Long.valueOf(m.group(2)), m.group(1), false);
        }
        m = REPORT.matcher(path);
        if (m.matches()) {
            return new PrivacyTarget(Kind.REPORT, PrivacyItem.PII_REPORT, null, m.group(1), false);
        }
        return null;
    }

    private static PrivacyTarget clientPath(Long clientId, String sub, String subId, String subSub) {
        if (sub == null) {
            return new PrivacyTarget(Kind.CLIENT, PrivacyItem.PROFILE, clientId, null, false);
        }
        return switch (sub.toLowerCase(Locale.ROOT)) {
            case "identifiers" -> new PrivacyTarget(Kind.CLIENT, PrivacyItem.IDENTIFIERS, clientId, null, false);
            case "familymembers" -> new PrivacyTarget(Kind.CLIENT, PrivacyItem.FAMILY, clientId, null, false);
            case "contacts" -> new PrivacyTarget(Kind.CLIENT, PrivacyItem.CONTACTS, clientId, null, false);
            case "complianceprofile" -> new PrivacyTarget(Kind.CLIENT, PrivacyItem.COMPLIANCE_PROFILE, clientId, null, false);
            case "images" -> new PrivacyTarget(Kind.FILE, PrivacyItem.PHOTO, clientId, null, true);
            // The document list (names and descriptions) stays visible; the files are withheld.
            case "documents" ->
                new PrivacyTarget(Kind.FILE, PrivacyItem.DOCUMENTS, clientId, subId, subId != null && "attachment".equals(subSub));
            default -> null;
        };
    }

    /** True for a write (POST, PUT, PATCH) path whose body may carry clients' personal data. */
    public static boolean isWriteWithPersonalData(String path) {
        if (path == null) {
            return false;
        }
        return CLIENT_LIST.matcher(path).matches() || CLIENT.matcher(path).matches() || ADDRESSES.matcher(path).matches()
                || DATATABLE.matcher(path).matches();
    }
}
