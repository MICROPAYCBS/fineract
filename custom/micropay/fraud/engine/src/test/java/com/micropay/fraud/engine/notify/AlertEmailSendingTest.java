/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.notify;

import static org.assertj.core.api.Assertions.assertThat;

import com.micropay.fraud.engine.alert.AlertType;
import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.config.RuleSet;
import com.micropay.fraud.engine.notify.FakeMailServer.Mail;
import com.micropay.fraud.engine.scoring.Severity;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Alert emails over SMTP to a local mail server.
 */
class AlertEmailSendingTest {

    private FakeMailServer mail;

    @BeforeEach
    void start() throws IOException {
        mail = new FakeMailServer();
    }

    @AfterEach
    void stop() throws IOException {
        mail.close();
    }

    private AlertEmailNotifier notifier(String from, String username, List<String> firstTenant) {
        return new AlertEmailNotifier(
                new FraudEngineProperties.Notify(false, List.of(), from, Severity.HIGH, "https://cbs.example.com/fraud/alerts/{id}",
                        new FraudEngineProperties.Smtp("127.0.0.1", mail.port(), username, "secret", false, false, 5_000)),
                tenant -> tenant.equals("first") ? new RuleSet.NotifyRules(true, Severity.MEDIUM, firstTenant)
                        : new RuleSet.NotifyRules(true, Severity.HIGH, List.of("second@example.com")));
    }

    private static AlertRaised alert(long id, String tenant, Severity severity) {
        return new AlertRaised(id, tenant, AlertType.TRANSACTION, severity, 81, 3L, "Withdrew 4500");
    }

    @Test
    void theAlertGoesToEveryRecipientOfItsTenant() throws InterruptedException {
        final AlertEmailNotifier notifier = notifier("fraud@example.com", "mailer", List.of("a@example.com", " b@example.com "));

        notifier.onAlertRaised(alert(12L, "first", Severity.MEDIUM));

        final Mail sent = mail.next(20);
        assertThat(sent).isNotNull();
        assertThat(sent.from()).contains("fraud@example.com");
        assertThat(sent.recipients()).hasSize(2).anyMatch(to -> to.contains("a@example.com")).anyMatch(to -> to.contains("b@example.com"));
        assertThat(new String(Base64.getDecoder().decode(sent.login()), StandardCharsets.UTF_8)).endsWith("\0mailer\0secret");
        assertThat(sent.content()).contains("Subject: Fraud alert 12: high-risk".replace("high", "medium"))
                .contains("https://cbs.example.com/fraud/alerts/12");
        notifier.stop();
    }

    @Test
    void eachTenantsOwnRulesDecideAndAnAddressThatCannotBeReadDoesNotStopLaterAlerts() throws InterruptedException {
        final AlertEmailNotifier notifier = notifier("", "", List.of("not an address"));

        notifier.onAlertRaised(alert(1L, "second", Severity.MEDIUM));
        notifier.onAlertRaised(alert(2L, "first", Severity.HIGH));
        notifier.onAlertRaised(alert(3L, "second", Severity.HIGH));

        final Mail sent = mail.next(20);
        assertThat(sent).isNotNull();
        assertThat(sent.content()).contains("Fraud alert 3");
        assertThat(sent.login()).isNull();
        assertThat(sent.recipients()).singleElement().asString().contains("second@example.com");
        assertThat(mail.next(1)).isNull();
        notifier.stop();
    }
}
