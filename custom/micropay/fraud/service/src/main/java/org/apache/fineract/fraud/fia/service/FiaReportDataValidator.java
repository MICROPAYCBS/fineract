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
package org.apache.fineract.fraud.fia.service;

import static org.apache.fineract.fraud.fia.service.FiaConstants.ACCOUNT_TYPE_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.ACTION_TAKEN_MAX_LENGTH;
import static org.apache.fineract.fraud.fia.service.FiaConstants.ACTION_TAKEN_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.ALERTS_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.ALERT_ID_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.CLIENT_ID_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.DATE_FORMAT_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.DATE_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.EXCLUDED_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.EXCLUDE_REASON_MAX_LENGTH;
import static org.apache.fineract.fraud.fia.service.FiaConstants.FIA_REFERENCE_MAX_LENGTH;
import static org.apache.fineract.fraud.fia.service.FiaConstants.FIA_REFERENCE_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.GROUNDS_MAX_LENGTH;
import static org.apache.fineract.fraud.fia.service.FiaConstants.GROUNDS_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.LOCALE_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.MAX_ALERTS;
import static org.apache.fineract.fraud.fia.service.FiaConstants.MAX_TRANSACTIONS;
import static org.apache.fineract.fraud.fia.service.FiaConstants.NOTE_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.REASON_MAX_LENGTH;
import static org.apache.fineract.fraud.fia.service.FiaConstants.REASON_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.REPORT_TYPE_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.RESOURCE;
import static org.apache.fineract.fraud.fia.service.FiaConstants.SNAPSHOT_MAX_LENGTH;
import static org.apache.fineract.fraud.fia.service.FiaConstants.SNAPSHOT_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.SUBMITTED_ON_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.SUSPICION_FORMED_ON_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.TRANSACTIONS_PARAM;
import static org.apache.fineract.fraud.fia.service.FiaConstants.TRANSACTION_ID_PARAM;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.fraud.fia.data.FiaAlertData;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.data.FiaTransactionData;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.springframework.stereotype.Component;

/**
 * Validates the FIA report requests.
 */
@Component
@RequiredArgsConstructor
public class FiaReportDataValidator {

    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();
    private static final Gson GSON = new Gson();
    private static final Set<String> CONTENT_PARAMS = Set.of(CLIENT_ID_PARAM, SUSPICION_FORMED_ON_PARAM, GROUNDS_PARAM, ACTION_TAKEN_PARAM,
            ALERTS_PARAM, TRANSACTIONS_PARAM, DATE_FORMAT_PARAM, LOCALE_PARAM);
    private static final Set<String> CREATE_PARAMS;
    private static final Set<String> EXCLUSION_PARAMS = Set.of(ACCOUNT_TYPE_PARAM, TRANSACTION_ID_PARAM, EXCLUDED_PARAM, REASON_PARAM);
    private static final Set<String> RUN_PARAMS = Set.of(DATE_PARAM);
    private static final Set<String> NOTE_PARAMS = Set.of(NOTE_PARAM);
    private static final Set<String> REJECT_PARAMS = Set.of(REASON_PARAM);
    private static final Set<String> SUBMITTED_PARAMS = Set.of(FIA_REFERENCE_PARAM, SUBMITTED_ON_PARAM, DATE_FORMAT_PARAM, LOCALE_PARAM,
            NOTE_PARAM);

    static {
        final Set<String> create = new LinkedHashSet<>(CONTENT_PARAMS);
        create.add(REPORT_TYPE_PARAM);
        CREATE_PARAMS = Set.copyOf(create);
    }

    private final FromJsonHelper fromJsonHelper;

    public record TransactionRef(String accountType, Long transactionId) {
    }

    /**
     * The content of a report. A field not sent is null (keep as is); alerts and transactions, when sent, replace the
     * current lists.
     */
    public record ContentValues(FiaReportType type, Long clientId, boolean clientSent, LocalDate suspicionFormedOn,
            boolean suspicionFormedOnSent, String grounds, boolean groundsSent, String actionTaken, boolean actionTakenSent,
            List<FiaAlertData> alerts, List<TransactionRef> transactions) {
    }

    public record SubmittedValues(String fiaReference, LocalDate submittedOn, String note) {
    }

    /** Exclude a line of a report (with a reason) or include it again. */
    public record ExclusionValues(String accountType, Long transactionId, boolean excluded, String reason) {
    }

    public ExclusionValues validateExclusion(String json) {
        final JsonElement element = parse(json, EXCLUSION_PARAMS);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        final String accountType = StringUtils
                .upperCase(StringUtils.trimToNull(fromJsonHelper.extractStringNamed(ACCOUNT_TYPE_PARAM, element)), Locale.ROOT);
        if (!FiaTransactionData.SAVINGS.equals(accountType) && !FiaTransactionData.LOAN.equals(accountType)) {
            validator.reset().parameter(ACCOUNT_TYPE_PARAM).value(accountType).failWithCodeAndMessage("invalid",
                    "Account type must be SAVINGS or LOAN");
        }
        final Long transactionId = fromJsonHelper.extractLongNamed(TRANSACTION_ID_PARAM, element);
        validator.reset().parameter(TRANSACTION_ID_PARAM).value(transactionId).notNull().longGreaterThanZero();
        final Boolean excluded = fromJsonHelper.extractBooleanNamed(EXCLUDED_PARAM, element);
        validator.reset().parameter(EXCLUDED_PARAM).value(excluded).notNull();
        final String reason = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(REASON_PARAM, element));
        if (Boolean.TRUE.equals(excluded)) {
            validator.reset().parameter(REASON_PARAM).value(reason).notBlank().notExceedingLengthOf(EXCLUDE_REASON_MAX_LENGTH);
        }
        validator.throwValidationErrors();
        return new ExclusionValues(accountType, transactionId, Boolean.TRUE.equals(excluded), reason);
    }

    /**
     * The day a large cash run covers: date (yyyy-MM-dd) when sent, else the previous business day. Cannot be after the
     * business date.
     */
    public LocalDate validateRunDate(String json, LocalDate businessDate) {
        final JsonElement element = parseOrEmpty(json, RUN_PARAMS);
        final String value = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(DATE_PARAM, element));
        if (value == null) {
            return businessDate.minusDays(1);
        }
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE).parameter(DATE_PARAM).value(value);
        LocalDate day = null;
        try {
            day = LocalDate.parse(value);
        } catch (java.time.format.DateTimeParseException e) {
            validator.failWithCodeAndMessage("invalid", "date must be yyyy-MM-dd");
        }
        if (day != null && day.isAfter(businessDate)) {
            validator.failWithCodeAndMessage("in.future", "The day to report cannot be after the business date (" + businessDate + ")");
        }
        validator.throwValidationErrors();
        return day;
    }

    public ContentValues validateCreate(String json, LocalDate today) {
        return content(json, CREATE_PARAMS, true, today);
    }

    public ContentValues validateUpdate(String json, LocalDate today) {
        return content(json, CONTENT_PARAMS, false, today);
    }

    public String validateNote(String json) {
        final JsonElement element = parseOrEmpty(json, NOTE_PARAMS);
        final String note = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(NOTE_PARAM, element));
        final List<ApiParameterError> errors = new ArrayList<>();
        new DataValidatorBuilder(errors).resource(RESOURCE).parameter(NOTE_PARAM).value(note).ignoreIfNull()
                .notExceedingLengthOf(REASON_MAX_LENGTH).throwValidationErrors();
        return note;
    }

    public String validateReject(String json) {
        final JsonElement element = parse(json, REJECT_PARAMS);
        final String reason = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(REASON_PARAM, element));
        final List<ApiParameterError> errors = new ArrayList<>();
        new DataValidatorBuilder(errors).resource(RESOURCE).parameter(REASON_PARAM).value(reason).notBlank()
                .notExceedingLengthOf(REASON_MAX_LENGTH).throwValidationErrors();
        return reason;
    }

    public SubmittedValues validateSubmitted(String json, LocalDate today, LocalDate approvedOn) {
        final JsonElement element = parse(json, SUBMITTED_PARAMS);
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);
        final String reference = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(FIA_REFERENCE_PARAM, element));
        validator.reset().parameter(FIA_REFERENCE_PARAM).value(reference).notBlank().notExceedingLengthOf(FIA_REFERENCE_MAX_LENGTH);
        final LocalDate submittedOn = element.getAsJsonObject().has(SUBMITTED_ON_PARAM)
                ? fromJsonHelper.extractLocalDateNamed(SUBMITTED_ON_PARAM, element)
                : null;
        validator.reset().parameter(SUBMITTED_ON_PARAM).value(submittedOn).notNull();
        if (submittedOn != null && submittedOn.isAfter(today)) {
            validator.reset().parameter(SUBMITTED_ON_PARAM).value(submittedOn).failWithCodeAndMessage("in.future",
                    "The submission date cannot be in the future");
        }
        if (submittedOn != null && approvedOn != null && submittedOn.isBefore(approvedOn)) {
            validator.reset().parameter(SUBMITTED_ON_PARAM).value(submittedOn).failWithCodeAndMessage("before.approval",
                    "The submission date cannot be before the report was approved (" + approvedOn + ")");
        }
        final String note = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(NOTE_PARAM, element));
        validator.reset().parameter(NOTE_PARAM).value(note).ignoreIfNull().notExceedingLengthOf(REASON_MAX_LENGTH);
        validator.throwValidationErrors();
        return new SubmittedValues(reference, submittedOn, note);
    }

    private ContentValues content(String json, Set<String> supported, boolean create, LocalDate today) {
        final JsonElement element = parse(json, supported);
        final JsonObject object = element.getAsJsonObject();
        final List<ApiParameterError> errors = new ArrayList<>();
        final DataValidatorBuilder validator = new DataValidatorBuilder(errors).resource(RESOURCE);

        FiaReportType type = null;
        if (create) {
            final String typeValue = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(REPORT_TYPE_PARAM, element));
            type = typeValue == null ? FiaReportType.STR : FiaReportType.parse(typeValue).orElse(null);
            if (type == null) {
                validator.reset().parameter(REPORT_TYPE_PARAM).value(typeValue).failWithCodeAndMessage("invalid",
                        "Report type must be STR");
            } else if (type != FiaReportType.STR) {
                validator.reset().parameter(REPORT_TYPE_PARAM).value(typeValue).failWithCodeAndMessage("not.supported",
                        "Large cash transaction reports are made by the nightly job, not by hand");
            }
        }

        final boolean clientSent = object.has(CLIENT_ID_PARAM);
        final Long clientId = clientSent ? fromJsonHelper.extractLongNamed(CLIENT_ID_PARAM, element) : null;
        if (create || clientSent) {
            validator.reset().parameter(CLIENT_ID_PARAM).value(clientId).notNull().longGreaterThanZero();
        }

        final boolean suspicionSent = object.has(SUSPICION_FORMED_ON_PARAM);
        final LocalDate suspicion = suspicionSent ? fromJsonHelper.extractLocalDateNamed(SUSPICION_FORMED_ON_PARAM, element) : null;
        if (suspicion != null && suspicion.isAfter(today)) {
            validator.reset().parameter(SUSPICION_FORMED_ON_PARAM).value(suspicion).failWithCodeAndMessage("in.future",
                    "The date suspicion was formed cannot be in the future");
        }

        final boolean groundsSent = object.has(GROUNDS_PARAM);
        final String grounds = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(GROUNDS_PARAM, element));
        validator.reset().parameter(GROUNDS_PARAM).value(grounds).ignoreIfNull().notExceedingLengthOf(GROUNDS_MAX_LENGTH);
        final boolean actionSent = object.has(ACTION_TAKEN_PARAM);
        final String action = StringUtils.trimToNull(fromJsonHelper.extractStringNamed(ACTION_TAKEN_PARAM, element));
        validator.reset().parameter(ACTION_TAKEN_PARAM).value(action).ignoreIfNull().notExceedingLengthOf(ACTION_TAKEN_MAX_LENGTH);

        List<FiaAlertData> alerts = null;
        if (object.has(ALERTS_PARAM) && !object.get(ALERTS_PARAM).isJsonNull()) {
            alerts = new ArrayList<>();
            final JsonElement value = object.get(ALERTS_PARAM);
            if (!value.isJsonArray()) {
                validator.reset().parameter(ALERTS_PARAM).failWithCodeAndMessage("not.a.list", "Alerts must be a list");
            } else {
                final JsonArray array = value.getAsJsonArray();
                if (array.size() > MAX_ALERTS) {
                    validator.reset().parameter(ALERTS_PARAM).failWithCodeAndMessage("too.many", "At most " + MAX_ALERTS + " alerts");
                }
                final Set<Long> seen = new LinkedHashSet<>();
                for (JsonElement item : array) {
                    final Long alertId = item.isJsonObject() ? fromJsonHelper.extractLongNamed(ALERT_ID_PARAM, item) : null;
                    if (alertId == null || alertId <= 0) {
                        validator.reset().parameter(ALERTS_PARAM + "." + ALERT_ID_PARAM).value(alertId).failWithCodeAndMessage("invalid",
                                "Each alert needs an alertId");
                        continue;
                    }
                    if (!seen.add(alertId)) {
                        continue;
                    }
                    Map<String, Object> snapshot = null;
                    final JsonElement snap = item.getAsJsonObject().get(SNAPSHOT_PARAM);
                    if (snap != null && snap.isJsonObject()) {
                        if (snap.toString().length() > SNAPSHOT_MAX_LENGTH) {
                            validator.reset().parameter(ALERTS_PARAM + "." + SNAPSHOT_PARAM).value(alertId)
                                    .failWithCodeAndMessage("too.long", "The copy of alert " + alertId + " is too long");
                        } else {
                            snapshot = GSON.fromJson(snap, MAP_TYPE);
                        }
                    }
                    alerts.add(new FiaAlertData(alertId, snapshot));
                }
            }
        }

        List<TransactionRef> transactions = null;
        if (object.has(TRANSACTIONS_PARAM) && !object.get(TRANSACTIONS_PARAM).isJsonNull()) {
            transactions = new ArrayList<>();
            final JsonElement value = object.get(TRANSACTIONS_PARAM);
            if (!value.isJsonArray()) {
                validator.reset().parameter(TRANSACTIONS_PARAM).failWithCodeAndMessage("not.a.list", "Transactions must be a list");
            } else {
                final JsonArray array = value.getAsJsonArray();
                if (array.size() > MAX_TRANSACTIONS) {
                    validator.reset().parameter(TRANSACTIONS_PARAM).failWithCodeAndMessage("too.many",
                            "At most " + MAX_TRANSACTIONS + " transactions");
                }
                final Set<TransactionRef> seen = new LinkedHashSet<>();
                for (JsonElement item : array) {
                    final String accountType = item.isJsonObject()
                            ? StringUtils.upperCase(StringUtils.trimToNull(fromJsonHelper.extractStringNamed(ACCOUNT_TYPE_PARAM, item)),
                                    Locale.ROOT)
                            : null;
                    final Long transactionId = item.isJsonObject() ? fromJsonHelper.extractLongNamed(TRANSACTION_ID_PARAM, item) : null;
                    if (!FiaTransactionData.SAVINGS.equals(accountType) && !FiaTransactionData.LOAN.equals(accountType)) {
                        validator.reset().parameter(TRANSACTIONS_PARAM + "." + ACCOUNT_TYPE_PARAM).value(accountType)
                                .failWithCodeAndMessage("invalid", "Account type must be SAVINGS or LOAN");
                        continue;
                    }
                    if (transactionId == null || transactionId <= 0) {
                        validator.reset().parameter(TRANSACTIONS_PARAM + "." + TRANSACTION_ID_PARAM).value(transactionId)
                                .failWithCodeAndMessage("invalid", "Each transaction needs a transactionId");
                        continue;
                    }
                    final TransactionRef ref = new TransactionRef(accountType, transactionId);
                    if (seen.add(ref)) {
                        transactions.add(ref);
                    }
                }
            }
        }
        validator.throwValidationErrors();
        return new ContentValues(type, clientId, clientSent, suspicion, suspicionSent, grounds, groundsSent, action, actionSent, alerts,
                transactions);
    }

    private JsonElement parse(String json, Set<String> supported) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }
        fromJsonHelper.checkForUnsupportedParameters(MAP_TYPE, json, supported);
        final JsonElement element = fromJsonHelper.parse(json);
        if (element == null || !element.isJsonObject()) {
            throw new InvalidJsonException();
        }
        return element;
    }

    private JsonElement parseOrEmpty(String json, Set<String> supported) {
        return StringUtils.isBlank(json) ? new JsonObject() : parse(json, supported);
    }
}
