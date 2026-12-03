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
package com.micropay.fineract.privacy.erasure;

import com.micropay.fineract.privacy.service.PrivacySettings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.contentstore.service.ContentStoreService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Anonymises one customer: the name becomes "Erased client {id}", contact details, identity numbers and the date of
 * birth are cleared, and addresses, contacts, family members, identification documents, the photo, documents (with
 * their files), other bank accounts and personal fields elsewhere are removed. Accounts, transactions and the general
 * ledger are kept. Runs in the caller's transaction; stored files are deleted as it goes (they cannot be rolled back,
 * so this runs last).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ClientAnonymiser {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,63}");

    private final JdbcTemplate jdbcTemplate;
    private final PrivacySettings settings;
    private final ContentStoreService contentStore;

    /** What was erased, as counts per kind (for the evidence record). */
    public Map<String, Object> anonymise(Long clientId) {
        final Map<String, Object> erased = new LinkedHashMap<>();
        final String erasedText = ErasureConstants.ERASED_TEXT;

        // Documents (signature included) and their files; identifiers' documents too
        jdbcTemplate.update("UPDATE m_client_consent SET evidence_document_id = NULL, notes = NULL WHERE client_id = ?", clientId);
        final List<Map<String, Object>> documents = jdbcTemplate.queryForList("SELECT id, location, storage_type_enum FROM m_document "
                + "WHERE (parent_entity_type = 'clients' AND parent_entity_id = ?) OR (parent_entity_type = 'client_identifiers' AND "
                + "parent_entity_id IN (SELECT id FROM m_client_identifier WHERE client_id = ?))", clientId, clientId);
        int filesLeft = 0;
        for (Map<String, Object> document : documents) {
            jdbcTemplate.update("DELETE FROM m_document WHERE id = ?", document.get("id"));
            if (!deleteFile(document.get("location"), document.get("storage_type_enum"))) {
                filesLeft++;
            }
        }
        erased.put("documents", documents.size());

        // Photo
        final List<Long> imageIds = jdbcTemplate.queryForList("SELECT image_id FROM m_client WHERE id = ? AND image_id IS NOT NULL",
                Long.class, clientId);
        int photos = 0;
        for (Long imageId : imageIds) {
            final List<Map<String, Object>> images = jdbcTemplate
                    .queryForList("SELECT location, storage_type_enum FROM m_image WHERE id = ?", imageId);
            jdbcTemplate.update("UPDATE m_client SET image_id = NULL WHERE id = ?", clientId);
            jdbcTemplate.update("DELETE FROM m_image WHERE id = ?", imageId);
            for (Map<String, Object> image : images) {
                if (!deleteFile(image.get("location"), image.get("storage_type_enum"))) {
                    filesLeft++;
                }
            }
            photos++;
        }
        erased.put("photo", photos);
        erased.put("filesNotDeleted", filesLeft);

        erased.put("identifiers", jdbcTemplate.update("DELETE FROM m_client_identifier WHERE client_id = ?", clientId));
        final List<Long> addressIds = jdbcTemplate.queryForList("SELECT address_id FROM m_client_address WHERE client_id = ?", Long.class,
                clientId);
        erased.put("addresses", jdbcTemplate.update("DELETE FROM m_client_address WHERE client_id = ?", clientId));
        for (Long addressId : addressIds) {
            jdbcTemplate.update(
                    "DELETE FROM m_address WHERE id = ? AND NOT EXISTS (SELECT 1 FROM m_client_address ca WHERE ca.address_id = ?)",
                    addressId, addressId);
        }
        erased.put("contacts", updateIfTable("m_client_contact", "DELETE FROM m_client_contact WHERE client_id = ?", clientId));
        erased.put("familyMembers", jdbcTemplate.update("DELETE FROM m_family_members WHERE client_id = ?", clientId));
        erased.put("otherBankAccounts",
                updateIfTable("m_client_other_bank_account", "DELETE FROM m_client_other_bank_account WHERE client_id = ?", clientId));
        erased.put("incomeSources",
                updateIfTable("m_client_income_source", "UPDATE m_client_income_source SET employer_business_name = NULL, "
                        + "employer_address = NULL, occupation = NULL, supporting_document = NULL, remarks = NULL WHERE client_id = ?",
                        clientId));
        erased.put("complianceProfile",
                updateIfTable("m_client_compliance_profile", "UPDATE m_client_compliance_profile SET "
                        + "pep_position = NULL, pep_relative_name = NULL, fatca_registration_no = NULL, dpf_alternative_bank_name = NULL, "
                        + "dpf_alternative_account_number = NULL WHERE client_id = ?", clientId));
        erased.put("beneficialOwners",
                updateIfTable("m_client_ubo", "UPDATE m_client_ubo SET ubo_name = 'Erased', "
                        + "identification_type_id = NULL, identification_number = NULL, nationality_country_id = NULL WHERE client_id = ?",
                        clientId));
        jdbcTemplate.update("UPDATE m_client_non_person SET incorp_no = NULL, remarks = NULL WHERE client_id = ?", clientId);
        erased.put("consentNotes",
                jdbcTemplate.queryForObject("SELECT COUNT(*) FROM m_client_consent WHERE client_id = ?", Long.class, clientId));
        erased.put("notes", jdbcTemplate.update("UPDATE m_note SET note = ? WHERE client_id = ? OR savings_account_id IN "
                + "(SELECT id FROM m_savings_account WHERE client_id = ?) OR loan_id IN (SELECT id FROM m_loan WHERE client_id = ?) "
                + "OR share_account_id IN (SELECT id FROM m_share_account WHERE client_id = ?)", erasedText, clientId, clientId, clientId,
                clientId));
        erased.put("smsMessages", updateIfTable("sms_messages_outbound",
                "UPDATE sms_messages_outbound SET mobile_no = NULL, message = ? WHERE client_id = ?", erasedText, clientId));
        erased.put("emailMessages",
                updateIfTable("scheduled_email_messages_outbound",
                        "UPDATE scheduled_email_messages_outbound SET email_address = NULL, message = ? WHERE client_id = ?", erasedText,
                        clientId));
        erased.put("datatableColumns", datatables(clientId));

        // The customer record itself, last
        final Map<String, Object> client = jdbcTemplate.queryForMap("SELECT fullname FROM m_client WHERE id = ?", clientId);
        final String name = ErasureConstants.erasedName(clientId);
        final boolean entity = client.get("fullname") != null;
        jdbcTemplate.update(
                "UPDATE m_client SET firstname = ?, middlename = NULL, lastname = ?, fullname = ?, display_name = ?, "
                        + "date_of_birth = NULL, mobile_no = NULL, alternative_mobile_no = NULL, email_address = NULL, "
                        + "alternative_email_address = NULL, external_id = NULL, tax_identification_number = NULL WHERE id = ?",
                entity ? null : "Erased", entity ? null : "client " + clientId, entity ? name : null, name, clientId);
        erased.put("profile", 1);
        return erased;
    }

    /**
     * Nulls the configured personal-data columns of the client's data tables. Returns how many columns were cleared.
     */
    private int datatables(Long clientId) {
        int cleared = 0;
        final List<String> tables = jdbcTemplate.queryForList(
                "SELECT registered_table_name FROM x_registered_table WHERE application_table_name = 'm_client'", String.class);
        for (String table : tables) {
            if (!NAME.matcher(table).matches()) {
                continue;
            }
            final List<String> columns = new ArrayList<>();
            for (String column : settings.personalDatatableColumns(table)) {
                if (NAME.matcher(column).matches()) {
                    columns.add(column);
                }
            }
            if (columns.isEmpty()) {
                continue;
            }
            final String set = String.join(" = NULL, ", columns) + " = NULL";
            jdbcTemplate.update("UPDATE " + table + " SET " + set + " WHERE client_id = ?", clientId);
            cleared += columns.size();
        }
        return cleared;
    }

    private int updateIfTable(String table, String sql, Object... args) {
        final Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_name = ?", Long.class,
                table);
        return count != null && count > 0 ? jdbcTemplate.update(sql, args) : 0;
    }

    /** Deletes a stored file kept by the content store in use. False when it could not be deleted. */
    private boolean deleteFile(Object location, Object storageType) {
        if (location == null) {
            return true;
        }
        if (storageType instanceof Number type && type.intValue() != contentStore.getType().getValue()) {
            log.warn("Erasure: a file is kept in another content store ({}) and was not deleted", type);
            return false;
        }
        try {
            contentStore.delete(location.toString());
            return true;
        } catch (RuntimeException e) {
            log.warn("Erasure: a file could not be deleted: {}", e.getMessage());
            return false;
        }
    }
}
