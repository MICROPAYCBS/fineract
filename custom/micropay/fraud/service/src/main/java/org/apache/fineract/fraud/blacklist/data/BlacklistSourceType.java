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

/**
 * Where a blacklist entry came from. Entries from a watchlist match, a fraud alert or a credit bureau get the matching
 * tag set automatically.
 */
public enum BlacklistSourceType {

    MANUAL(null), //
    WATCHLIST(BlacklistFlag.SANCTIONS_MATCH), //
    FRAUD_ALERT(BlacklistFlag.FRAUD), //
    CREDIT_BUREAU(BlacklistFlag.CREDIT_BUREAU), //
    REGULATOR(null);

    private final BlacklistFlag impliedTag;

    BlacklistSourceType(BlacklistFlag impliedTag) {
        this.impliedTag = impliedTag;
    }

    /** The tag an entry from this source always carries, or null. */
    public BlacklistFlag impliedTag() {
        return impliedTag;
    }
}
