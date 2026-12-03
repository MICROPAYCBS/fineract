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
package com.micropay.fineract.privacy.mask;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.micropay.fineract.privacy.PrivacyConstants;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.fineract.infrastructure.core.service.StringUtil;

/**
 * Masks clients' personal data in API responses. Values keep their last four characters (StringUtil.maskValue); a date
 * of birth keeps its year only. Objects that had values masked list them in {@value PrivacyConstants#MASKED_FIELDS}.
 */
public final class PiiMasker {

    /** Fields masked wherever they appear in a client's data, by JSON name. */
    public static final Set<String> MASKED_KEYS = Set.of("mobileNo", "alternativeMobileNo", "mobileNumber", "emailAddress",
            "alternativeEmailAddress", "email", "contactValue", "documentKey", "taxIdentificationNumber", "street", "addressLine1",
            "addressLine2", "addressLine3", "accountNumber", "dpfAlternativeAccountNumber", "fatcaRegistrationNo");
    /** Dates of birth: only the year is kept. */
    public static final Set<String> BIRTH_DATE_KEYS = Set.of("dateOfBirth");

    /** A value as masked here: an optional first character, two or more asterisks, at most four characters. */
    private static final Pattern MASKED_VALUE = Pattern.compile("^[^*]?\\*{2,}[^*]{0,4}$");
    private static final Pattern BIRTH_HEADER = Pattern.compile("(?i).*(birth|\\bdob\\b).*");
    private static final Pattern YEAR = Pattern.compile("(?<!\\d)(1[89]\\d\\d|2\\d\\d\\d)(?!\\d)");

    private PiiMasker() {}

    /** The masked form of a value: the last four characters, or only asterisks for values of six or fewer. */
    public static String maskValue(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        if (value.length() <= 6) {
            return "****";
        }
        return StringUtil.maskValue(value);
    }

    /** True when the value looks like one masked here (so must not be saved back). */
    public static boolean isMasked(String value) {
        return value != null && MASKED_VALUE.matcher(value).matches();
    }

    /**
     * Masks one client's data (a client, its identifiers, addresses, family members, contacts or compliance profile),
     * at any depth.
     */
    public static JsonElement maskClientData(JsonElement element) {
        if (element == null) {
            return null;
        }
        if (element.isJsonArray()) {
            for (JsonElement item : element.getAsJsonArray()) {
                maskClientData(item);
            }
        } else if (element.isJsonObject()) {
            maskObject(element.getAsJsonObject());
        }
        return element;
    }

    private static void maskObject(JsonObject object) {
        final Set<String> masked = new LinkedHashSet<>();
        final List<Map.Entry<String, JsonElement>> entries = new ArrayList<>(object.entrySet());
        for (Map.Entry<String, JsonElement> entry : entries) {
            final String key = entry.getKey();
            final JsonElement value = entry.getValue();
            if (value == null || value.isJsonNull()) {
                continue;
            }
            if (MASKED_KEYS.contains(key) && value.isJsonPrimitive()) {
                if (value.getAsString().isEmpty()) {
                    continue;
                }
                object.addProperty(key, maskValue(value.getAsString()));
                masked.add(key);
            } else if (BIRTH_DATE_KEYS.contains(key)) {
                object.add(key, JsonNull.INSTANCE);
                final Integer year = birthYear(value);
                if (year != null) {
                    object.addProperty(key + PrivacyConstants.BIRTH_YEAR_SUFFIX, year);
                }
                masked.add(key);
            } else if (value.isJsonObject() || value.isJsonArray()) {
                maskClientData(value);
            }
        }
        addMarker(object, masked);
    }

    /**
     * Masks a page or list of clients ({@code {pageItems: [...]}} or a plain array): each client the user may not see
     * (by its id).
     */
    public static JsonElement maskClientList(JsonElement element, LongPredicate mayNotSee) {
        JsonArray items = null;
        if (element != null && element.isJsonArray()) {
            items = element.getAsJsonArray();
        } else if (element != null && element.isJsonObject() && element.getAsJsonObject().has("pageItems")
                && element.getAsJsonObject().get("pageItems").isJsonArray()) {
            items = element.getAsJsonObject().getAsJsonArray("pageItems");
        }
        if (items == null) {
            return element;
        }
        for (JsonElement item : items) {
            if (item.isJsonObject()) {
                final Long id = clientId(item.getAsJsonObject());
                if (id == null || mayNotSee.test(id)) {
                    maskObject(item.getAsJsonObject());
                }
            }
        }
        return element;
    }

    /** The id of a client object ("id"), or null. */
    public static Long clientId(JsonObject client) {
        final JsonElement id = client.get("id");
        if (id != null && id.isJsonPrimitive() && id.getAsJsonPrimitive().isNumber()) {
            return id.getAsLong();
        }
        return null;
    }

    /**
     * Masks columns of a data table or report. Handles rows as objects ({@code [{col: value}]}, one object) and the
     * generic result set ({@code {columnHeaders: [{columnName}], data: [{row: [...]}]}}). Returns the names of the
     * columns masked.
     */
    public static Set<String> maskColumns(JsonElement element, Predicate<String> isPersonal) {
        final Set<String> masked = new LinkedHashSet<>();
        if (element == null) {
            return masked;
        }
        if (element.isJsonObject() && element.getAsJsonObject().has("columnHeaders")) {
            maskGenericResultSet(element.getAsJsonObject(), isPersonal, masked);
        } else if (element.isJsonArray()) {
            for (JsonElement row : element.getAsJsonArray()) {
                if (row.isJsonObject()) {
                    maskRow(row.getAsJsonObject(), isPersonal, masked);
                }
            }
        } else if (element.isJsonObject()) {
            maskRow(element.getAsJsonObject(), isPersonal, masked);
        }
        return masked;
    }

    private static void maskRow(JsonObject row, Predicate<String> isPersonal, Set<String> maskedAll) {
        final Set<String> masked = new LinkedHashSet<>();
        for (Map.Entry<String, JsonElement> entry : new ArrayList<>(row.entrySet())) {
            if (isPersonal.test(entry.getKey()) && entry.getValue() != null && entry.getValue().isJsonPrimitive()) {
                row.add(entry.getKey(), maskCell(entry.getKey(), entry.getValue()));
                masked.add(entry.getKey());
            }
        }
        maskedAll.addAll(masked);
        addMarker(row, masked);
    }

    private static void maskGenericResultSet(JsonObject result, Predicate<String> isPersonal, Set<String> masked) {
        final JsonArray headers = result.getAsJsonArray("columnHeaders");
        final List<Integer> columns = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        for (int i = 0; i < headers.size(); i++) {
            final JsonElement header = headers.get(i);
            if (header.isJsonObject() && header.getAsJsonObject().has("columnName")) {
                final String name = header.getAsJsonObject().get("columnName").getAsString();
                if (isPersonal.test(name)) {
                    columns.add(i);
                    names.add(name);
                }
            }
        }
        if (columns.isEmpty() || !result.has("data") || !result.get("data").isJsonArray()) {
            return;
        }
        masked.addAll(names);
        for (JsonElement entry : result.getAsJsonArray("data")) {
            final JsonArray row = entry.isJsonObject() && entry.getAsJsonObject().has("row") ? entry.getAsJsonObject().getAsJsonArray("row")
                    : entry.isJsonArray() ? entry.getAsJsonArray() : null;
            if (row == null) {
                continue;
            }
            for (int k = 0; k < columns.size(); k++) {
                final int i = columns.get(k);
                if (i < row.size() && row.get(i) != null && row.get(i).isJsonPrimitive()) {
                    row.set(i, maskCell(names.get(k), row.get(i)));
                }
            }
        }
        final JsonArray marker = new JsonArray();
        names.forEach(marker::add);
        result.add(PrivacyConstants.MASKED_FIELDS, marker);
    }

    private static JsonElement maskCell(String column, JsonElement value) {
        final String text = value.getAsString();
        if (BIRTH_HEADER.matcher(column).matches()) {
            final Integer year = yearIn(text);
            return year == null ? new JsonPrimitive("****") : new JsonPrimitive(year + "-**-**");
        }
        return new JsonPrimitive(maskValue(text));
    }

    /**
     * Masks the columns of a CSV whose header is personal data. Fields may be quoted ("a, b"); line breaks inside
     * quotes are kept. Returns the CSV unchanged when no column is masked.
     */
    public static String maskCsv(String csv, Predicate<String> isPersonal, Set<String> maskedColumns) {
        if (csv == null || csv.isEmpty()) {
            return csv;
        }
        final List<List<String>> rows = CsvRows.parse(csv);
        if (rows.isEmpty()) {
            return csv;
        }
        final List<String> header = rows.get(0);
        final List<Integer> columns = new ArrayList<>();
        for (int i = 0; i < header.size(); i++) {
            if (isPersonal.test(header.get(i).trim())) {
                columns.add(i);
                maskedColumns.add(header.get(i).trim());
            }
        }
        if (columns.isEmpty()) {
            return csv;
        }
        for (int r = 1; r < rows.size(); r++) {
            final List<String> row = rows.get(r);
            for (int i : columns) {
                if (i < row.size() && !row.get(i).isEmpty()) {
                    row.set(i, maskCell(header.get(i), new JsonPrimitive(row.get(i))).getAsString());
                }
            }
        }
        return CsvRows.write(rows, csv.contains("\r\n") ? "\r\n" : "\n", csv.endsWith("\n"));
    }

    /** The year of a date of birth: [y, m, d], "yyyy-MM-dd", "dd MMMM yyyy" and the like. */
    static Integer birthYear(JsonElement value) {
        if (value.isJsonArray() && !value.getAsJsonArray().isEmpty() && value.getAsJsonArray().get(0).isJsonPrimitive()) {
            return value.getAsJsonArray().get(0).getAsInt();
        }
        if (value.isJsonPrimitive()) {
            return yearIn(value.getAsString());
        }
        return null;
    }

    private static Integer yearIn(String text) {
        final Matcher m = YEAR.matcher(text == null ? "" : text);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }

    private static void addMarker(JsonObject object, Set<String> masked) {
        if (masked.isEmpty()) {
            return;
        }
        final JsonArray marker = object.has(PrivacyConstants.MASKED_FIELDS) && object.get(PrivacyConstants.MASKED_FIELDS).isJsonArray()
                ? object.getAsJsonArray(PrivacyConstants.MASKED_FIELDS)
                : new JsonArray();
        for (String key : masked) {
            if (!marker.contains(new JsonPrimitive(key))) {
                marker.add(key);
            }
        }
        object.add(PrivacyConstants.MASKED_FIELDS, marker);
    }
}
