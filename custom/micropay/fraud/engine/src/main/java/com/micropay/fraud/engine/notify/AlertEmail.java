/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.notify;

import com.micropay.fraud.engine.alert.AlertType;
import java.util.Locale;

/**
 * The text of an alert email. Kept free of mail classes so it can be tested on its own.
 */
public record AlertEmail(String subject, String body) {

    /**
     * @param alertUrl
     *            the staff app's address for one alert with {@code {id}} where the id goes, or blank for no link
     */
    public static AlertEmail of(AlertRaised alert, String alertUrl) {
        final String kind = alert.type() == AlertType.WATCHLIST ? "watchlist" : "transaction";
        final String severity = alert.severity().name().toLowerCase(Locale.ROOT);
        final String subject = String.format(Locale.ROOT, "Fraud alert %d: %s-risk %s alert (score %d)", alert.alertId(), severity, kind,
                alert.score());
        final StringBuilder body = new StringBuilder();
        body.append(String.format(Locale.ROOT, "A %s-risk %s alert was raised and needs review.%n%n", severity, kind));
        body.append(String.format(Locale.ROOT, "Alert: %d%nScore: %d%nTenant: %s%n", alert.alertId(), alert.score(), alert.tenantId()));
        if (alert.clientId() != null) {
            body.append(String.format(Locale.ROOT, "Customer: %d%n", alert.clientId()));
        }
        if (alert.summary() != null && !alert.summary().isBlank()) {
            body.append(String.format(Locale.ROOT, "Reason: %s%n", alert.summary()));
        }
        if (alertUrl != null && !alertUrl.isBlank()) {
            body.append(String.format(Locale.ROOT, "%nReview it: %s%n", alertUrl.replace("{id}", String.valueOf(alert.alertId()))));
        }
        body.append(String.format(Locale.ROOT, "%nSent by the Micropay fraud engine. Do not reply.%n"));
        return new AlertEmail(subject, body.toString());
    }
}
