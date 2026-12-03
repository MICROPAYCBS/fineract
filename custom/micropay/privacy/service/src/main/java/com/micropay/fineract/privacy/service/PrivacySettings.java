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
package com.micropay.fineract.privacy.service;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The privacy module's settings (micropay-privacy.properties). */
@Component
public class PrivacySettings {

    private final boolean enabled;
    private final int revealMinutes;
    private final int dedupMinutes;
    private final Set<String> datatableColumns;
    private final Pattern reportColumnPattern;

    public PrivacySettings(@Value("${fineract.module.privacy.enabled:true}") boolean enabled,
            @Value("${fineract.module.privacy.reveal-minutes:15}") int revealMinutes,
            @Value("${fineract.module.privacy.access-log-dedup-minutes:15}") int dedupMinutes,
            @Value("${fineract.module.privacy.datatable-pii-columns:}") String datatableColumns,
            @Value("${fineract.module.privacy.report-pii-column-pattern:(?i).*(mobile|phone|e-?mail|birth).*}") String reportColumnPattern) {
        this.enabled = enabled;
        this.revealMinutes = Math.max(1, revealMinutes);
        this.dedupMinutes = Math.max(0, dedupMinutes);
        this.datatableColumns = Arrays.stream(datatableColumns == null ? new String[0] : datatableColumns.split(","))
                .map(s -> s.trim().toLowerCase(Locale.ROOT)).filter(s -> !s.isEmpty()).collect(Collectors.toUnmodifiableSet());
        this.reportColumnPattern = Pattern.compile(reportColumnPattern);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getRevealMinutes() {
        return revealMinutes;
    }

    public int getDedupMinutes() {
        return dedupMinutes;
    }

    /** True for a data table column configured as personal data. */
    public boolean isPersonalDatatableColumn(String table, String column) {
        return table != null && column != null && datatableColumns.contains((table + "." + column).toLowerCase(Locale.ROOT));
    }

    public boolean hasPersonalDatatableColumns(String table) {
        final String prefix = table == null ? "" : table.toLowerCase(Locale.ROOT) + ".";
        return datatableColumns.stream().anyMatch(c -> c.startsWith(prefix));
    }

    /** True for a report column whose header looks like personal data. */
    public boolean isPersonalReportColumn(String header) {
        return header != null && reportColumnPattern.matcher(header).matches();
    }
}
