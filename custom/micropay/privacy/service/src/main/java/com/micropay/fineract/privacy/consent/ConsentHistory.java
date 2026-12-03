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
package com.micropay.fineract.privacy.consent;

import java.time.LocalDate;
import java.util.List;

/** Works out a purpose's consent in force from its records, and whether a new record may be added. */
public final class ConsentHistory {

    /** No record for the purpose: consent is treated as not given. */
    public static final String NOT_RECORDED = "NOT_RECORDED";

    /**
     * The consent in force for one purpose.
     *
     * @param status
     *            GIVEN, WITHDRAWN or NOT_RECORDED
     * @param givenOnDate
     *            when the consent now in force, or the one last withdrawn, was given
     * @param withdrawnOnDate
     *            when it was withdrawn, if it is withdrawn
     * @param latest
     *            the latest record, or null
     */
    public record Current(String status, LocalDate givenOnDate, LocalDate withdrawnOnDate, ConsentRecord latest) {

        public boolean given() {
            return ConsentStatus.GIVEN.name().equals(status);
        }
    }

    private ConsentHistory() {}

    /** The consent in force, from one purpose's records oldest first. */
    public static Current current(List<ConsentRecord> oldestFirst) {
        if (oldestFirst == null || oldestFirst.isEmpty()) {
            return new Current(NOT_RECORDED, null, null, null);
        }
        final ConsentRecord latest = oldestFirst.get(oldestFirst.size() - 1);
        LocalDate given = null;
        for (int i = oldestFirst.size() - 1; i >= 0; i--) {
            if (oldestFirst.get(i).status() == ConsentStatus.GIVEN) {
                given = oldestFirst.get(i).consentDate();
                break;
            }
        }
        return latest.status() == ConsentStatus.GIVEN ? new Current(ConsentStatus.GIVEN.name(), latest.consentDate(), null, latest)
                : new Current(ConsentStatus.WITHDRAWN.name(), given, latest.consentDate(), latest);
    }

    /**
     * Why the change may not be recorded (a message code suffix), or null when it may: consent already given is not
     * given again, consent not given cannot be withdrawn, and the date may be neither in the future nor before the last
     * change.
     */
    public static String refusal(ConsentRecord latest, ConsentStatus change, LocalDate date, LocalDate today) {
        if (date.isAfter(today)) {
            return "consentDate.in.future";
        }
        if (latest != null && date.isBefore(latest.consentDate())) {
            return "consentDate.before.last.change";
        }
        if (change == ConsentStatus.GIVEN && latest != null && latest.status() == ConsentStatus.GIVEN) {
            return "already.given";
        }
        if (change == ConsentStatus.WITHDRAWN && (latest == null || latest.status() == ConsentStatus.WITHDRAWN)) {
            return "not.given";
        }
        return null;
    }
}
