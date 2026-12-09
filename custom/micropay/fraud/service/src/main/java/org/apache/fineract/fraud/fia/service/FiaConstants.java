/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.service;

/**
 * Names shared by the FIA reports API, commands and configuration.
 */
public final class FiaConstants {

    public static final String ENTITY = "FIAREPORT";
    public static final String RESOURCE = "fia.report";

    public static final String ACTION_CREATE = "CREATE";
    public static final String ACTION_UPDATE = "UPDATE";
    public static final String ACTION_DELETE = "DELETE";
    public static final String ACTION_SUBMIT = "SUBMIT";
    public static final String ACTION_APPROVE = "APPROVE";
    public static final String ACTION_REJECT = "REJECT";
    public static final String ACTION_MARKSUBMITTED = "MARKSUBMITTED";
    public static final String ACTION_EXPORT = "EXPORT";
    public static final String ACTION_EXCLUDE = "EXCLUDE";

    /** The large cash run: entity and action of its command and permission (RUN_FIALCTR). */
    public static final String LCTR_ENTITY = "FIALCTR";
    public static final String ACTION_RUN = "RUN";

    public static final String EVENT_CREATED = "CREATED";
    public static final String EVENT_UPDATED = "UPDATED";
    public static final String EVENT_SENT_FOR_APPROVAL = "SENT_FOR_APPROVAL";
    public static final String EVENT_APPROVED = "APPROVED";
    public static final String EVENT_REJECTED = "REJECTED";
    public static final String EVENT_SUBMITTED = "SUBMITTED";
    public static final String EVENT_EXPORTED = "EXPORTED";
    public static final String EVENT_BUILT = "BUILT";

    public static final String REPORT_TYPE_PARAM = "reportType";
    public static final String CLIENT_ID_PARAM = "clientId";
    public static final String SUSPICION_FORMED_ON_PARAM = "suspicionFormedOn";
    public static final String GROUNDS_PARAM = "grounds";
    public static final String ACTION_TAKEN_PARAM = "actionTaken";
    public static final String ALERTS_PARAM = "alerts";
    public static final String ALERT_ID_PARAM = "alertId";
    public static final String SNAPSHOT_PARAM = "snapshot";
    public static final String TRANSACTIONS_PARAM = "transactions";
    public static final String ACCOUNT_TYPE_PARAM = "accountType";
    public static final String TRANSACTION_ID_PARAM = "transactionId";
    public static final String REASON_PARAM = "reason";
    public static final String NOTE_PARAM = "note";
    public static final String FIA_REFERENCE_PARAM = "fiaReference";
    public static final String SUBMITTED_ON_PARAM = "submittedOn";
    public static final String DATE_FORMAT_PARAM = "dateFormat";
    public static final String LOCALE_PARAM = "locale";
    public static final String EXCLUDED_PARAM = "excluded";
    public static final String DATE_PARAM = "date";

    public static final int GROUNDS_MAX_LENGTH = 8000;
    public static final int GROUNDS_MIN_LENGTH_TO_SUBMIT = 30;
    public static final int ACTION_TAKEN_MAX_LENGTH = 2000;
    public static final int REASON_MAX_LENGTH = 1000;
    public static final int EXCLUDE_REASON_MAX_LENGTH = 500;
    public static final int FIA_REFERENCE_MAX_LENGTH = 100;
    public static final int SNAPSHOT_MAX_LENGTH = 8000;
    public static final int MAX_ALERTS = 50;
    public static final int MAX_TRANSACTIONS = 500;

    /** Configuration keys, under fineract.module.fraud.fia. */
    public static final String PROPERTY_PREFIX = "fineract.module.fraud.fia.";
    public static final String STR_DUE_WORKING_DAYS_PROPERTY = PROPERTY_PREFIX + "str-due-working-days";
    public static final String LOCAL_CURRENCY_PROPERTY = PROPERTY_PREFIX + "local-currency";

    private FiaConstants() {}
}
