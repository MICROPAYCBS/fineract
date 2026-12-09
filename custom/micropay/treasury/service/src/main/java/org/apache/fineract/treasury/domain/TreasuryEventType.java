/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.domain;

/**
 * The treasury events that post to the GL, as recorded in {@code m_treasury_posting}.
 */
public enum TreasuryEventType {

    TRANSFER_SEND("TFS"), //
    TRANSFER_RECEIVE("TFR"), //
    TRANSFER_SEND_REVERSAL("TFSX"), //
    TRANSFER_RECEIVE_REVERSAL("TFRX"), //
    STATEMENT_ADJUSTMENT("SA"), //
    STATEMENT_ADJUSTMENT_REVERSAL("SAX"), //
    DEAL_SETTLEMENT("DS"), //
    DEAL_ACCRUAL("DA"), //
    DEAL_CASHFLOW("DC"), //
    DEAL_TERMINATION("DT"), //
    DEAL_VALUATION("DV"), //
    DEAL_IMPAIRMENT("DE"), //
    FX_REVALUATION("FXR"), //
    FX_REVALUATION_REVERSAL("FXRX"); //

    private final String code;

    TreasuryEventType(final String code) {
        this.code = code;
    }

    /** Short code used in the journal transaction id. */
    public String code() {
        return this.code;
    }
}
