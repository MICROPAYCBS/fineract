/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.consent;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** One row of m_client_consent with its labels. */
public record ConsentRecord(long id, long purposeId, String purposeKey, String purposeName, ConsentStatus status, LocalDate consentDate,
        long channelId, String channelKey, String channelName, Long evidenceDocumentId, String evidenceDocumentName, String notes,
        Long capturedById, String capturedByUsername, LocalDateTime capturedOnUtc) {
}
