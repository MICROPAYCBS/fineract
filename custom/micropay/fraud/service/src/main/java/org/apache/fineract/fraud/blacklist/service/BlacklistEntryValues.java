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
package org.apache.fineract.fraud.blacklist.service;

import java.time.LocalDate;
import java.util.Set;
import org.apache.fineract.fraud.blacklist.data.BlacklistFlag;
import org.apache.fineract.fraud.blacklist.data.BlacklistSourceType;

/**
 * The fields of a blacklist entry a user can set.
 */
public record BlacklistEntryValues(Long reasonId, Long categoryId, Long riskId, BlacklistSourceType sourceType, String reference,
        LocalDate startDate, LocalDate endDate, LocalDate reviewDate, Set<BlacklistFlag> flags, String comments) {
}
