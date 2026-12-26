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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Clears personal data that is kept outside the customer record: payment details, ids given by other systems,
 * guarantors who are not customers, and text that staff typed on blacklist entries, holds, risk reviews and accounts.
 * Codes, dates, amounts and users stay. Attached documents and FIA reports are never touched. Safe to run again.
 */
@Component
@RequiredArgsConstructor
public class LinkedDataEraser {

    /** In the evidence record: tells that this step was done. */
    static final String AUDIT_ENTRIES = "auditEntries";

    private static final String SAVINGS = "(SELECT id FROM m_savings_account WHERE client_id = ?)";
    private static final String LOANS = "(SELECT id FROM m_loan WHERE client_id = ?)";
    private static final String WC_LOANS = "(SELECT id FROM m_wc_loan WHERE client_id = ?)";

    private final JdbcTemplate jdbcTemplate;
    private final AuditTrailMasker auditTrailMasker;

    /** What was cleared, as counts per kind. */
    public Map<String, Object> erase(Long clientId) {
        final Map<String, Object> erased = new LinkedHashMap<>();
        final String text = ErasureConstants.ERASED_TEXT;

        int payments = 0;
        for (String details : new String[] {
                "SELECT payment_detail_id FROM m_savings_account_transaction WHERE savings_account_id IN " + SAVINGS,
                "SELECT payment_detail_id FROM m_loan_transaction WHERE loan_id IN " + LOANS,
                "SELECT payment_detail_id FROM m_client_transaction WHERE client_id = ?",
                "SELECT payment_detail_id FROM m_share_account_transactions WHERE account_id IN (SELECT id FROM m_share_account WHERE client_id = ?)",
                "SELECT payment_detail_id FROM m_wc_loan_transaction WHERE wc_loan_id IN " + WC_LOANS }) {
            // the receipt number stays: it links the payment to the bank's own paper
            payments += update(1,
                    "UPDATE m_payment_detail SET " + mask("account_number") + ", " + mask("check_number") + ", " + mask("bank_number")
                            + ", " + mask("routing_code") + " WHERE (account_number IS NOT NULL OR check_number IS NOT NULL OR "
                            + "bank_number IS NOT NULL OR routing_code IS NOT NULL) AND id IN (" + details + ")",
                    clientId);
        }
        erased.put("paymentDetails", payments);

        int externalIds = 0;
        for (String table : new String[] { "m_savings_account", "m_loan", "m_share_account", "m_wc_loan" }) {
            externalIds += update(1, "UPDATE " + table + " SET external_id = NULL WHERE external_id IS NOT NULL AND client_id = ?",
                    clientId);
        }
        erased.put("accountExternalIds", externalIds);

        // type 1 is a guarantor who is a customer: that customer's own record holds the details
        erased.put("guarantors", update(1, "UPDATE m_guarantor SET firstname = 'Erased', lastname = NULL, dob = NULL, "
                + "address_line_1 = NULL, address_line_2 = NULL, city = NULL, state = NULL, country = NULL, zip = NULL, house_phone_number = NULL, "
                + "mobile_number = NULL, comment = NULL, national_id_number = NULL WHERE type_enum <> 1 AND loan_id IN " + LOANS,
                clientId));
        erased.put("paymentAddresses", update(1, "DELETE FROM interop_identifier WHERE account_id IN " + SAVINGS, clientId));

        erased.put("blacklistEntries", updateIfTable("m_client_blacklist", 1, "UPDATE m_client_blacklist SET customer_name = '"
                + ErasureConstants.erasedName(clientId) + "', reference = NULL, comments = NULL WHERE client_id = ?", clientId));
        erased.put("fraudHolds",
                updateIfTable("m_fraud_hold", 3,
                        "UPDATE m_fraud_hold SET reason = '" + text + "', external_reference = NULL, release_note = NULL "
                                + "WHERE (entity_type = 'CLIENT' AND entity_id = ?) OR (entity_type = 'SAVINGS_ACCOUNT' AND entity_id IN "
                                + SAVINGS + ") OR (entity_type = 'LOAN' AND entity_id IN " + LOANS + ")",
                        clientId));
        erased.put("riskReviews", updateIfTable("m_client_risk_override", 1,
                "UPDATE m_client_risk_override SET reason = '" + text + "', decision_note = NULL WHERE client_id = ?", clientId)
                + updateIfTable("m_client_risk_score", 1,
                        "UPDATE m_client_risk_score SET review_note = NULL WHERE review_note IS NOT NULL AND client_id = ?", clientId)
                + updateIfTable("m_client_industry_approval", 1,
                        "UPDATE m_client_industry_approval SET reason = '" + text + "' WHERE client_id = ?", clientId));
        erased.put("accountComments",
                update(1, "UPDATE m_loan_collateral SET description = NULL WHERE description IS NOT NULL AND loan_id IN " + LOANS, clientId)
                        + update(1,
                                "UPDATE m_loan_reschedule_request SET reschedule_reason_comment = NULL WHERE reschedule_reason_comment "
                                        + "IS NOT NULL AND loan_id IN " + LOANS,
                                clientId)
                        + update(1, "UPDATE m_loan SET npa_reason_note = NULL WHERE npa_reason_note IS NOT NULL AND client_id = ?",
                                clientId)
                        + update(1,
                                "UPDATE m_savings_account SET reason_for_block = NULL WHERE reason_for_block IS NOT NULL AND client_id = ?",
                                clientId)
                        + update(1,
                                "UPDATE m_savings_account_transaction SET reason_for_block = NULL WHERE reason_for_block IS NOT NULL AND "
                                        + "savings_account_id IN " + SAVINGS,
                                clientId)
                        + update(1, "UPDATE m_wc_loan_note SET note = '" + text + "' WHERE wc_loan_id IN " + WC_LOANS, clientId));

        erased.put(AUDIT_ENTRIES, auditTrailMasker.mask(clientId));
        return erased;
    }

    private static String mask(String column) {
        return column + " = CASE WHEN " + column + " IS NULL THEN NULL ELSE '" + ErasureConstants.ERASED_TEXT + "' END";
    }

    /** Every parameter of these statements is the customer's id. */
    private int update(int parameters, String sql, Long clientId) {
        return jdbcTemplate.update(sql, Collections.nCopies(parameters, clientId).toArray());
    }

    private int updateIfTable(String table, int parameters, String sql, Long clientId) {
        final Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_name = ?", Long.class,
                table);
        return count != null && count > 0 ? update(parameters, sql, clientId) : 0;
    }
}
