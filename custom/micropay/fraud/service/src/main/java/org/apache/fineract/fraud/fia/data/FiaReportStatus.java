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
package org.apache.fineract.fraud.fia.data;

import java.util.Locale;
import java.util.Optional;

/**
 * Where a report to the FIA stands. DRAFT and REJECTED can be changed by the preparer; PENDING_APPROVAL waits for a
 * second user; APPROVED holds the final XML and can no longer change; SUBMITTED carries FIA's reference and is kept as
 * it is.
 */
public enum FiaReportStatus {

    DRAFT, PENDING_APPROVAL, APPROVED, SUBMITTED, REJECTED;

    /** The preparer may still change the report. */
    public boolean editable() {
        return this == DRAFT || this == REJECTED;
    }

    /** Not yet with the FIA: the due date still applies. */
    public boolean open() {
        return this != SUBMITTED;
    }

    public static Optional<FiaReportStatus> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        final String normalized = value.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        for (FiaReportStatus status : values()) {
            if (status.name().equals(normalized)) {
                return Optional.of(status);
            }
        }
        return Optional.empty();
    }
}
