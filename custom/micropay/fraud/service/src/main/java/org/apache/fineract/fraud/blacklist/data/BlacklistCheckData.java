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
package org.apache.fineract.fraud.blacklist.data;

import java.util.List;

/**
 * Result of checking an identification number before a new customer is created: the existing customers holding that
 * number who have a blacklist entry in force. {@code blocksAccountOpening} is true when one of those entries blocks
 * account opening, in which case the new customer must not be onboarded.
 */
public record BlacklistCheckData(String identifier, boolean blocksAccountOpening, List<Match> matches) {

    public record Match(Long clientId, String clientName, String clientAccountNo, String identifierType, List<BlacklistEntryData> entries) {
    }
}
