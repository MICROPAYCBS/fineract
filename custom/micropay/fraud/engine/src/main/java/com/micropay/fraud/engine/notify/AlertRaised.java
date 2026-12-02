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
package com.micropay.fraud.engine.notify;

import com.micropay.fraud.engine.alert.AlertType;
import com.micropay.fraud.engine.scoring.Severity;

/**
 * Published when an alert is stored. Listeners act on it only after the transaction commits, so a rolled-back alert is
 * never announced.
 *
 * @param summary
 *            the strongest reason, in words, for the message body
 */
public record AlertRaised(Long alertId, String tenantId, AlertType type, Severity severity, int score, Long clientId, String summary) {
}
