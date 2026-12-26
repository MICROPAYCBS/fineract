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

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.micropay.fineract.privacy.service.PrivacySettings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Masks one customer's personal values in the two tables that keep every change as it was sent:
 * m_portfolio_command_source and m_command. Who did what, when and to which customer stays; only the values of personal
 * fields are replaced. Entries about FIA reports, erasures, legal holds and scoring decisions are left alone: they are
 * the proof of what the bank did.
 */
@Component
@RequiredArgsConstructor
public class AuditTrailMasker {

    /** Fields (in lower case) whose value can identify a person, or is text that staff typed. */
    private static final Set<String> PERSONAL = Set.of(
            // names
            "firstname", "middlename", "lastname", "fullname", "displayname", "clientname", "customername", "uboname", "peprelativename",
            "pepposition", "accountname", "accountholdername",
            // birth and contact
            "dateofbirth", "dob", "mobileno", "alternativemobileno", "mobilenumber", "housephonenumber", "phonenumber", "contactvalue",
            "emailaddress", "alternativeemailaddress", "email",
            // identity
            "documentkey", "identificationnumber", "nationalid", "nationalidnumber", "taxidentificationnumber", "incorpnumber", "incorpno",
            "fatcaregistrationno", "externalid", "resourceexternalid", "subresourceexternalid", "clientexternalid", "savingsexternalid",
            "loanexternalid",
            // address
            "address", "street", "addressline1", "addressline2", "addressline3", "towncity", "townvillage", "city", "countydistrict",
            "postalcode", "zip", "latitude", "longitude",
            // work
            "employerbusinessname", "employeraddress", "occupation", "supportingdocument",
            // accounts elsewhere and payment details
            "accountnumber", "checknumber", "banknumber", "routingcode", "bankname", "branchname", "dpfalternativebankname",
            "dpfalternativeaccountnumber",
            // free text
            "note", "notes", "comment", "comments", "remarks", "description", "reason", "reasonforblock", "reschedulereasoncomment",
            "npareasonnote", "reference", "externalreference", "releasenote", "reviewnote", "decisionnote");

    private static final String KEPT = "('FIAREPORT', 'FIALCTR', 'PRIVACYERASURE', 'LEGALHOLD', 'SCORING_DECISION')";
    private static final String SAVINGS = "(SELECT id FROM m_savings_account WHERE client_id = ?)";
    private static final String LOANS = "(SELECT id FROM m_loan WHERE client_id = ?)";
    private static final String SHARES = "(SELECT id FROM m_share_account WHERE client_id = ?)";
    private static final String CLIENT_ID = "clientId";
    private static final Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();

    private final JdbcTemplate jdbcTemplate;
    private final PrivacySettings settings;

    /** Masks the customer's entries in both tables. Returns how many entries were changed. */
    public int mask(Long clientId) {
        final Set<String> personal = new HashSet<>(PERSONAL);
        for (String table : jdbcTemplate.queryForList(
                "SELECT registered_table_name FROM x_registered_table WHERE application_table_name = 'm_client'", String.class)) {
            settings.personalDatatableColumns(table).forEach(column -> personal.add(column.toLowerCase(Locale.ROOT)));
        }
        return maskCommandSources(clientId, personal) + maskCommands(clientId, personal);
    }

    private int maskCommandSources(Long clientId, Set<String> personal) {
        final Map<Long, Entry> entries = new HashMap<>();
        final String select = "SELECT id, command_as_json, result FROM m_portfolio_command_source WHERE entity_name NOT IN " + KEPT;
        jdbcTemplate.query(
                select + " AND (client_id = ? OR result_client_id = ? OR (entity_name = 'CLIENT' AND (resource_id = ? OR "
                        + "result_resource_id = ?)) OR savings_account_id IN " + SAVINGS + " OR result_savings_account_id IN " + SAVINGS
                        + " OR loan_id IN " + LOANS + " OR result_loan_id IN " + LOANS
                        + " OR (entity_name = 'SHAREACCOUNT' AND (resource_id IN " + SHARES + " OR result_resource_id IN " + SHARES + ")))",
                rs -> {
                    entries.put(rs.getLong(1), new Entry(rs.getString(2), rs.getString(3)));
                }, clientId, clientId, clientId, clientId, clientId, clientId, clientId, clientId, clientId, clientId);
        // Some entries name the customer only inside the request or the result
        final String inText = "%\"clientId\"%" + clientId + "%";
        jdbcTemplate.query(select + " AND client_id IS NULL AND result_client_id IS NULL AND (command_as_json LIKE ? OR result LIKE ?)",
                rs -> {
                    final Entry entry = new Entry(rs.getString(2), rs.getString(3));
                    if (names(entry.request(), clientId) || names(entry.response(), clientId)) {
                        entries.put(rs.getLong(1), entry);
                    }
                }, inText, inText);
        int changed = 0;
        for (Map.Entry<Long, Entry> row : entries.entrySet()) {
            final Entry masked = row.getValue().mask(personal);
            final int ids = jdbcTemplate.update("UPDATE m_portfolio_command_source SET resource_external_id = NULL, "
                    + "subresource_external_id = NULL, loan_external_id = NULL, result_resource_external_id = NULL, "
                    + "result_subresource_external_id = NULL, result_loan_external_id = NULL WHERE id = ? AND (resource_external_id IS NOT NULL "
                    + "OR subresource_external_id IS NOT NULL OR loan_external_id IS NOT NULL OR result_resource_external_id IS NOT NULL OR "
                    + "result_subresource_external_id IS NOT NULL OR result_loan_external_id IS NOT NULL)", row.getKey());
            final boolean text = !masked.equals(row.getValue());
            if (text) {
                jdbcTemplate.update("UPDATE m_portfolio_command_source SET command_as_json = ?, result = ? WHERE id = ?", masked.request(),
                        masked.response(), row.getKey());
            }
            changed += text || ids > 0 ? 1 : 0;
        }
        return changed;
    }

    private int maskCommands(Long clientId, Set<String> personal) {
        final Map<String, Set<Long>> noted = Map.of("CLIENT", Set.of(clientId), //
                "LOAN", ids("SELECT id FROM m_loan WHERE client_id = ?", clientId), //
                "SAVING_ACCOUNT", ids("SELECT id FROM m_savings_account WHERE client_id = ?", clientId), //
                "SHARE_ACCOUNT", ids("SELECT id FROM m_share_account WHERE client_id = ?", clientId), //
                "LOAN_TRANSACTION", ids("SELECT id FROM m_loan_transaction WHERE loan_id IN " + LOANS, clientId), //
                "SAVINGS_TRANSACTION",
                ids("SELECT id FROM m_savings_account_transaction WHERE savings_account_id IN " + SAVINGS, clientId));
        final Map<Long, Entry> entries = new HashMap<>();
        final String inText = "%\"clientId\"%" + clientId + "%";
        // The table has no customer column. A note says what it is about by a type and an id.
        jdbcTemplate.query("SELECT id, request, response FROM m_command WHERE request LIKE ? OR response LIKE ? OR request LIKE ?", rs -> {
            final Entry entry = new Entry(rs.getString(2), rs.getString(3));
            if (names(entry.request(), clientId) || names(entry.response(), clientId) || isNoteOn(entry.request(), noted)) {
                entries.put(rs.getLong(1), entry);
            }
        }, inText, inText, "%\"note\"%");
        int changed = 0;
        for (Map.Entry<Long, Entry> row : entries.entrySet()) {
            final Entry masked = row.getValue().mask(personal);
            if (!masked.equals(row.getValue())) {
                changed += jdbcTemplate.update("UPDATE m_command SET request = ?, response = ? WHERE id = ?", masked.request(),
                        masked.response(), row.getKey());
            }
        }
        return changed;
    }

    private Set<Long> ids(String sql, Long clientId) {
        return new HashSet<>(jdbcTemplate.queryForList(sql, Long.class, clientId));
    }

    private static boolean names(String json, Long clientId) {
        return parse(json) instanceof JsonObject object && clientId.toString().equals(string(object, CLIENT_ID));
    }

    private static boolean isNoteOn(String json, Map<String, Set<Long>> noted) {
        if (!(parse(json) instanceof JsonObject object)) {
            return false;
        }
        final Set<Long> ids = noted.getOrDefault(StringUtils.defaultString(string(object, "type")), Set.of());
        final String id = string(object, "resourceId");
        return StringUtils.isNumeric(id) && ids.contains(Long.valueOf(id));
    }

    private static String string(JsonObject object, String name) {
        return object.get(name) instanceof JsonPrimitive value ? value.getAsString() : null;
    }

    private static JsonElement parse(String json) {
        try {
            return StringUtils.isBlank(json) ? null : JsonParser.parseString(json);
        } catch (JsonParseException e) {
            return null;
        }
    }

    /** The text with personal values replaced; the very same text when it holds none. */
    static String maskJson(String json, Set<String> personal) {
        if (StringUtils.isBlank(json)) {
            return json;
        }
        final JsonElement element = parse(json);
        if (element == null) {
            // Unreadable, so nobody can say what it holds
            return "{}";
        }
        final JsonElement masked = mask(element, false, personal);
        return masked.equals(element) ? json : GSON.toJson(masked);
    }

    private static JsonElement mask(JsonElement element, boolean replace, Set<String> personal) {
        if (element instanceof JsonObject object) {
            final JsonObject copy = new JsonObject();
            object.entrySet().forEach(
                    e -> copy.add(e.getKey(), mask(e.getValue(), personal.contains(e.getKey().toLowerCase(Locale.ROOT)), personal)));
            return copy;
        }
        if (element instanceof JsonArray array) {
            final List<JsonElement> items = new ArrayList<>();
            array.forEach(item -> items.add(mask(item, replace, personal)));
            final JsonArray copy = new JsonArray();
            items.forEach(copy::add);
            return copy;
        }
        if (replace && element instanceof JsonPrimitive value && !value.getAsString().isEmpty()) {
            return new JsonPrimitive(ErasureConstants.ERASED_TEXT);
        }
        return element;
    }

    private record Entry(String request, String response) {

        Entry mask(Set<String> personal) {
            return new Entry(maskJson(request, personal), maskJson(response, personal));
        }
    }
}
