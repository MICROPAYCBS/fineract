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

import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.config.RuleSet;
import com.micropay.fraud.engine.ruleset.RuleSetProvider;
import jakarta.annotation.PreDestroy;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Emails new alerts at or above {@code fraud.notifications.min-severity} to {@code fraud.notifications.to}, so analysts
 * learn about them without watching the queue. Off by default. Sending happens on its own thread after the alert is
 * committed: a slow or broken mail server never holds up scoring, and a failed send is logged, not retried.
 */
@Slf4j
@Component
public class AlertEmailNotifier {

    private static final int QUEUE = 100;

    private final FraudEngineProperties.Notify config;
    private final Function<String, RuleSet.NotifyRules> tenantRules;
    private final ThreadPoolExecutor sender = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(QUEUE), r -> {
        final Thread t = new Thread(r, "fraud-alert-email");
        t.setDaemon(true);
        return t;
    });

    /** Who gets which alerts follows each tenant's fraud rules; the mail server and sender are the engine's. */
    @Autowired
    public AlertEmailNotifier(FraudEngineProperties properties, RuleSetProvider ruleSets) {
        this(properties.notifications(), tenantId -> ruleSets.forTenant(tenantId).notifications());
    }

    /** With the fraud.notifications values for every tenant. */
    AlertEmailNotifier(FraudEngineProperties.Notify config) {
        this(config, tenantId -> new RuleSet.NotifyRules(config.enabled(), config.minSeverity(), config.to()));
    }

    AlertEmailNotifier(FraudEngineProperties.Notify config, Function<String, RuleSet.NotifyRules> tenantRules) {
        this.config = config;
        this.tenantRules = tenantRules;
        if (config.smtp().host().isBlank()) {
            log.info("No mail server in fraud.notifications.smtp.host: alert emails are off whatever the fraud rules say");
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAlertRaised(AlertRaised alert) {
        if (!wanted(alert)) {
            return;
        }
        final List<String> recipients = tenantRules.apply(alert.tenantId()).recipients();
        try {
            sender.execute(() -> send(alert, recipients));
        } catch (RejectedExecutionException e) {
            log.warn("Alert email for alert {} dropped: {} emails already waiting", alert.alertId(), QUEUE);
        }
    }

    boolean wanted(AlertRaised alert) {
        final RuleSet.NotifyRules rules = tenantRules.apply(alert.tenantId());
        return rules.enabled() && !rules.recipients().isEmpty() && !config.smtp().host().isBlank()
                && alert.severity().compareTo(rules.minSeverity()) >= 0;
    }

    private void send(AlertRaised alert, List<String> recipients) {
        final AlertEmail email = AlertEmail.of(alert, config.alertUrl());
        try {
            final MimeMessage message = new MimeMessage(session());
            if (!config.from().isBlank()) {
                message.setFrom(new InternetAddress(config.from()));
            }
            for (String to : recipients) {
                message.addRecipient(Message.RecipientType.TO, new InternetAddress(to));
            }
            message.setSubject(email.subject(), StandardCharsets.UTF_8.name());
            message.setText(email.body(), StandardCharsets.UTF_8.name());
            message.setSentDate(new Date());
            Transport.send(message);
            log.info("Alert email for alert {} sent to {} recipient(s)", alert.alertId(), recipients.size());
        } catch (MessagingException | RuntimeException | LinkageError e) {
            log.warn("Alert email for alert {} not sent: {}", alert.alertId(), e.getMessage());
        }
    }

    private Session session() {
        final FraudEngineProperties.Smtp smtp = config.smtp();
        final Properties props = new Properties();
        props.put("mail.smtp.host", smtp.host());
        props.put("mail.smtp.port", String.valueOf(smtp.port()));
        props.put("mail.smtp.connectiontimeout", String.valueOf(smtp.timeoutMs()));
        props.put("mail.smtp.timeout", String.valueOf(smtp.timeoutMs()));
        props.put("mail.smtp.writetimeout", String.valueOf(smtp.timeoutMs()));
        props.put("mail.smtp.starttls.enable", String.valueOf(smtp.startTls()));
        props.put("mail.smtp.starttls.required", String.valueOf(smtp.startTls()));
        props.put("mail.smtp.ssl.enable", String.valueOf(smtp.ssl()));
        if (smtp.username().isBlank()) {
            return Session.getInstance(props);
        }
        props.put("mail.smtp.auth", "true");
        return Session.getInstance(props, new Authenticator() {

            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(smtp.username(), smtp.password());
            }
        });
    }

    @PreDestroy
    void stop() {
        sender.shutdown();
    }
}
