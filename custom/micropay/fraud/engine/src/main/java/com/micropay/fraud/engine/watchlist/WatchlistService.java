/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.watchlist;

import com.micropay.fraud.engine.alert.AlertRepository;
import com.micropay.fraud.engine.alert.AlertType;
import com.micropay.fraud.engine.alert.WatchlistMatchData;
import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.config.RuleSet;
import com.micropay.fraud.engine.fineract.FineractClient;
import com.micropay.fraud.engine.notify.AlertRaised;
import com.micropay.fraud.engine.rule.RuleHit;
import com.micropay.fraud.engine.ruleset.RuleSetProvider;
import com.micropay.fraud.engine.scoring.Severity;
import com.micropay.fraud.engine.store.ClientProfileRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Screens names against the loaded lists and turns matches into watchlist alerts.
 */
@Slf4j
@Service
public class WatchlistService {

    /** At most this many listed entries are recorded on one alert. */
    static final int MAX_MATCHES_PER_ALERT = 10;
    static final int HIGH_FROM = 95;
    static final int MEDIUM_FROM = 90;
    public static final String REASON_PREFIX = "WATCHLIST_";

    private final WatchlistRepository lists;
    private final ClientProfileRepository clients;
    private final AlertRepository alerts;
    private final FineractClient fineract;
    private final FraudEngineProperties.Watchlist config;
    private final RuleSetProvider ruleSets;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final AtomicReference<WatchlistIndex> index = new AtomicReference<>();
    private final Object alertLock = new Object();

    public WatchlistService(WatchlistRepository lists, ClientProfileRepository clients, AlertRepository alerts, FineractClient fineract,
            FraudEngineProperties properties, RuleSetProvider ruleSets, ApplicationEventPublisher events, Clock clock) {
        this.lists = lists;
        this.clients = clients;
        this.alerts = alerts;
        this.fineract = fineract;
        this.config = properties.watchlist();
        this.ruleSets = ruleSets;
        this.events = events;
        this.clock = clock;
    }

    public boolean isEnabled() {
        return config.enabled();
    }

    /**
     * Rebuilds the in-memory index from the stored lists.
     */
    public WatchlistIndex reloadIndex() {
        final WatchlistIndex fresh = new WatchlistIndex(version(lists.sources()), lists.loadAll());
        index.set(fresh);
        log.info("Watchlist index loaded: {} entries, {} names", fresh.entryCount(), fresh.nameCount());
        return fresh;
    }

    public WatchlistIndex index() {
        final WatchlistIndex current = index.get();
        return current != null ? current : reloadIndex();
    }

    /**
     * Checks a name without raising an alert, for example before a client is created.
     */
    public List<WatchlistMatch> check(ScreeningSubject subject) {
        return search(index(), subject, ruleSets.forTenant(subject.tenantId()).watchlist());
    }

    /** Matches at or above the tenant's match threshold, on the lists the tenant screens against. */
    static List<WatchlistMatch> search(WatchlistIndex index, ScreeningSubject subject, RuleSet.WatchlistRules rules) {
        return index.search(subject, rules.matchThreshold()).stream().filter(m -> rules.screensAgainst(m.entry().source())).toList();
    }

    /**
     * Screens a stored client and raises one alert for the listed entries it newly matches.
     *
     * @return the new alert's id, empty when nothing new matched
     */
    @Transactional
    public Optional<Long> screenClient(ScreeningSubject subject) {
        final WatchlistIndex current = index();
        final RuleSet ruleSet = ruleSets.forTenant(subject.tenantId());
        final List<WatchlistMatch> found = search(current, subject, ruleSet.watchlist());
        final Instant now = clock.instant();
        Optional<Long> alertId = Optional.empty();
        if (!found.isEmpty()) {
            synchronized (alertLock) {
                final List<WatchlistMatch> fresh = found.stream().filter(
                        m -> !alerts.watchlistPairAlerted(subject.tenantId(), subject.clientId(), m.entry().source(), m.entry().uid()))
                        .limit(MAX_MATCHES_PER_ALERT).toList();
                if (!fresh.isEmpty()) {
                    alertId = Optional.of(raise(subject, fresh, ruleSet, now));
                }
            }
        }
        clients.markScreened(subject.tenantId(), subject.clientId(), screeningVersion(current, ruleSet.watchlist()), now);
        return alertId;
    }

    /**
     * What the tenant's clients are screened against now. A client last screened against anything else is due again.
     */
    public String screeningVersion(String tenantId) {
        return screeningVersion(index(), ruleSets.forTenant(tenantId).watchlist());
    }

    /** One value for the content of the lists, the match threshold and the lists switched off. */
    static String screeningVersion(WatchlistIndex index, RuleSet.WatchlistRules rules) {
        final TreeSet<String> off = new TreeSet<>();
        if (rules.sources() != null) {
            rules.sources().forEach((source, on) -> {
                if (Boolean.FALSE.equals(on)) {
                    off.add(source);
                }
            });
        }
        return sha256(index.version() + ";threshold:" + rules.matchThreshold() + ";off:" + String.join(",", off));
    }

    private Long raise(ScreeningSubject subject, List<WatchlistMatch> matches, RuleSet ruleSet, Instant now) {
        final int top = matches.get(0).score();
        final Severity severity = top >= HIGH_FROM ? Severity.HIGH : top >= MEDIUM_FROM ? Severity.MEDIUM : Severity.LOW;
        final List<RuleHit> reasons = new ArrayList<>();
        final List<WatchlistMatchData> rows = new ArrayList<>();
        for (WatchlistMatch m : matches) {
            reasons.add(new RuleHit(REASON_PREFIX + m.entry().source(), m.score(), describe(subject, m)));
            rows.add(new WatchlistMatchData(m.entry().source(), m.entry().uid(), m.entry().primaryName(), m.matchedName(), subject.name(),
                    m.score(), m.birthDateCheck().name(), m.entry().programs()));
        }
        final Long alertId = alerts.insertWatchlist(subject.tenantId(), subject.clientId(), top, severity, reasons, rows, ruleSet.version(),
                now);
        log.info("Watchlist alert {} for client {} of tenant {}: {} listed entries matched, best {} {} (score {})", alertId,
                subject.clientId(), subject.tenantId(), matches.size(), matches.get(0).entry().source(), matches.get(0).entry().uid(), top);
        events.publishEvent(new AlertRaised(alertId, subject.tenantId(), AlertType.WATCHLIST, severity, top, subject.clientId(),
                reasons.get(0).detail()));
        maybeHold(alertId, subject, matches.get(0), ruleSet.watchlist().autoHold());
        return alertId;
    }

    private void maybeHold(Long alertId, ScreeningSubject subject, WatchlistMatch best, FraudEngineProperties.WatchlistHold hold) {
        if (!hold.enabled() || best.score() < hold.minScore()) {
            return;
        }
        final String reason = "Watchlist alert " + alertId + ": matches " + best.entry().source() + " entry " + best.entry().uid() + " ("
                + best.entry().primaryName() + "), score " + best.score();
        fineract.placeHold(subject.tenantId(), "CLIENT", subject.clientId(), reason, "WATCHLIST", "fraud-alert-" + alertId)
                .ifPresent(holdId -> alerts.recordHold(alertId, holdId, clock.instant()));
    }

    static String describe(ScreeningSubject subject, WatchlistMatch m) {
        final StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "'%s' matches %s entry %s '%s'", subject.name(), m.entry().source(), m.entry().uid(),
                m.entry().primaryName()));
        if (!m.matchedName().equals(m.entry().primaryName())) {
            sb.append(" as '").append(m.matchedName()).append('\'');
        }
        sb.append(", name score ").append(m.nameScore());
        sb.append(switch (m.birthDateCheck()) {
            case MATCH -> ", date of birth matches";
            case CLOSE -> ", date of birth within a year";
            case MISMATCH -> ", date of birth differs";
            case UNKNOWN -> ", date of birth not compared";
        });
        if (!m.entry().programs().isEmpty()) {
            sb.append("; listed under ").append(String.join(", ", m.entry().programs()));
        }
        return sb.toString();
    }

    /**
     * One value for the content of all loaded lists, so clients are re-screened whenever any list changes.
     */
    static String version(List<WatchlistSourceStatus> sources) {
        final StringBuilder sb = new StringBuilder();
        for (WatchlistSourceStatus s : sources) {
            if (s.version() != null) {
                sb.append(s.source()).append(':').append(s.version()).append(';');
            }
        }
        return sha256(sb.toString());
    }

    private static String sha256(String text) {
        try {
            final byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
