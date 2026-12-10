/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** The rules for the engine's base URL. */
public final class FraudEngineUrls {

    private FraudEngineUrls() {}

    /** Trimmed, trailing slashes removed; "" for null. */
    public static String normalize(String url) {
        if (url == null) {
            return "";
        }
        return url.trim().replaceAll("/+$", "");
    }

    /**
     * An absolute http:// or https:// URL with a host, without user information, query or fragment, of at most
     * {@link FraudEngineConstants#BASE_URL_MAX_LENGTH} characters.
     */
    public static boolean isValid(String url) {
        if (url == null || url.isBlank() || url.length() > FraudEngineConstants.BASE_URL_MAX_LENGTH) {
            return false;
        }
        try {
            final URI uri = new URI(url);
            final String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            return uri.isAbsolute() && !uri.isOpaque() && ("http".equals(scheme) || "https".equals(scheme)) && uri.getHost() != null
                    && uri.getRawUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null;
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
