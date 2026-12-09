/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.erasure;

/**
 * Why a customer's data cannot be erased now.
 *
 * @param code
 *            NOT_CLOSED, RETENTION, OPEN_ACCOUNTS, GUARANTOR, FRAUD_HOLD, BLACKLIST, FIA_REPORT, OPEN_ALERTS,
 *            PENDING_APPROVALS, LEGAL_HOLD or ERASED
 * @param message
 *            for staff, in plain words
 */
public record ErasureBlock(String code, String message) {
}
