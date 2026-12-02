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

import static org.assertj.core.api.Assertions.assertThat;

import com.micropay.fraud.engine.alert.AlertType;
import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.scoring.Severity;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlertEmailNotifierTest {

    private static AlertRaised alert(Severity severity) {
        return new AlertRaised(12L, "default", AlertType.TRANSACTION, severity, 81, 3L, "Withdrew 4500 within an hour of receiving 5000");
    }

    private static AlertEmailNotifier notifier(boolean enabled, List<String> to, Severity min, String host) {
        return new AlertEmailNotifier(new FraudEngineProperties.Notify(enabled, to, "fraud@example.com", min, "",
                new FraudEngineProperties.Smtp(host, 587, "", "", true, false, 10_000)));
    }

    @Test
    void sendsOnlyWhenOnAndAtTheMinimumSeverity() {
        final AlertEmailNotifier high = notifier(true, List.of("analyst@example.com"), Severity.HIGH, "mail.example.com");
        assertThat(high.wanted(alert(Severity.HIGH))).isTrue();
        assertThat(high.wanted(alert(Severity.MEDIUM))).isFalse();
        assertThat(notifier(true, List.of("analyst@example.com"), Severity.MEDIUM, "mail.example.com").wanted(alert(Severity.MEDIUM)))
                .isTrue();
    }

    @Test
    void offByDefaultAndWithoutRecipientsOrServer() {
        assertThat(notifier(false, List.of("analyst@example.com"), Severity.HIGH, "mail.example.com").wanted(alert(Severity.HIGH)))
                .isFalse();
        assertThat(notifier(true, List.of(" "), Severity.HIGH, "mail.example.com").wanted(alert(Severity.HIGH))).isFalse();
        assertThat(notifier(true, null, Severity.HIGH, "mail.example.com").wanted(alert(Severity.HIGH))).isFalse();
        assertThat(notifier(true, List.of("analyst@example.com"), Severity.HIGH, "").wanted(alert(Severity.HIGH))).isFalse();
    }

    @Test
    void emailNamesTheAlertAndLinksToIt() {
        final AlertEmail email = AlertEmail.of(alert(Severity.HIGH), "https://cbs.example.com/fraud/alerts/{id}");
        assertThat(email.subject()).isEqualTo("Fraud alert 12: high-risk transaction alert (score 81)");
        assertThat(email.body()).contains("Customer: 3").contains("Reason: Withdrew 4500 within an hour of receiving 5000")
                .contains("Review it: https://cbs.example.com/fraud/alerts/12");
    }

    @Test
    void emailWithoutUrlHasNoLink() {
        final AlertEmail email = AlertEmail.of(new AlertRaised(7L, "default", AlertType.WATCHLIST, Severity.HIGH, 97, null, null), "");
        assertThat(email.subject()).isEqualTo("Fraud alert 7: high-risk watchlist alert (score 97)");
        assertThat(email.body()).doesNotContain("Review it").doesNotContain("Customer:");
    }
}
