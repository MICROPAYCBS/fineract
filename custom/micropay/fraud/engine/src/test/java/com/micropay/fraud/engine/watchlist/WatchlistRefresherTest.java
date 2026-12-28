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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fraud.engine.api.WatchlistController;
import com.micropay.fraud.engine.config.FraudEngineProperties;
import com.micropay.fraud.engine.event.ClientEvent;
import com.micropay.fraud.engine.event.PartyType;
import com.micropay.fraud.engine.fineract.FineractClient;
import com.micropay.fraud.engine.fineract.FineractClient.ClientSummary;
import com.micropay.fraud.engine.store.ClientProfileRepository;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.web.client.ResourceAccessException;

/** The nightly run when something goes wrong: a list that fails or shrinks, Fineract away, a run already going. */
class WatchlistRefresherTest {

    private static final Instant NOW = Instant.parse("2026-12-03T02:00:00Z");
    private static final LocalDate BORN = LocalDate.of(1980, 5, 1);

    private final WatchlistRepository lists = mock(WatchlistRepository.class);
    private final WatchlistService screening = mock(WatchlistService.class);
    private final ClientProfileRepository clients = mock(ClientProfileRepository.class);
    private final FineractClient fineract = mock(FineractClient.class);
    private final WatchlistProvider paid = mock(WatchlistProvider.class);
    private final Map<String, String> settings = new HashMap<>(Map.of("fraud.watchlist.tenants", "a,b"));

    @BeforeEach
    void setUp() throws IOException {
        when(paid.source()).thenReturn("PAID");
        when(paid.fetch()).thenReturn(list("v2", 4));
        when(lists.sources()).thenReturn(List.of());
        when(fineract.isEnabled()).thenReturn(true);
        when(screening.index()).thenReturn(WatchlistIndex.empty());
    }

    @SuppressWarnings("unchecked")
    private WatchlistRefresher refresher() {
        final FraudEngineProperties properties = new Binder(new MapConfigurationPropertySource(settings)).bindOrCreate("fraud",
                FraudEngineProperties.class);
        final BuiltInWatchlistProviders builtIn = mock(BuiltInWatchlistProviders.class);
        when(builtIn.providers()).thenReturn(List.of());
        final ObjectProvider<WatchlistProvider> extra = mock(ObjectProvider.class);
        when(extra.orderedStream()).thenAnswer(call -> Stream.of(paid));
        return new WatchlistRefresher(builtIn, extra, lists, screening, clients, fineract, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static WatchlistSnapshot list(String version, int entries) {
        return new WatchlistSnapshot("PAID", version,
                LongStream.range(0, entries)
                        .mapToObj(i -> new WatchlistEntry("PAID", "P-" + i, PartyType.PERSON, "Name " + i, List.of(), List.of(), List.of()))
                        .toList());
    }

    private void stored(String version, int entries) {
        final WatchlistSourceStatus status = new WatchlistSourceStatus("PAID", version, entries, NOW, NOW, null);
        when(lists.source("PAID")).thenReturn(status);
        when(lists.sources()).thenReturn(List.of(status));
    }

    // ---- lists

    @Test
    void aListThatFailsKeepsTheStoredCopy() throws IOException {
        when(paid.fetch()).thenThrow(new IOException("HTTP 503")).thenThrow(new IllegalStateException("bad row"));

        for (String reason : new String[] { "HTTP 503", "bad row" }) {
            assertThat(refresher().refreshLists()).singleElement().satisfies(result -> {
                assertThat(result.outcome()).isEqualTo(RefreshResult.Outcome.FAILED);
                assertThat(result.message()).contains(reason);
            });
            verify(lists).markChecked(eq("PAID"), eq(NOW), contains(reason));
        }
        verify(lists, never()).replace(any(), any());
        verify(screening, times(2)).reloadIndex();
    }

    @Test
    void aListThatLostMoreThanHalfIsRefused() throws IOException {
        stored("v1", 9);
        assertThat(refresher().refreshLists()).extracting(RefreshResult::message)
                .containsExactly("Refused: 4 entries read against 9 stored");
        verify(lists, never()).replace(any(), any());

        stored("v1", 8);
        assertThat(refresher().refreshLists()).extracting(RefreshResult::outcome).containsExactly(RefreshResult.Outcome.LOADED);

        stored(null, 0);
        assertThat(refresher().refreshLists()).extracting(RefreshResult::outcome).containsExactly(RefreshResult.Outcome.LOADED);
    }

    @Test
    void anEmptyFirstListIsRefused() throws IOException {
        when(paid.fetch()).thenReturn(list("v1", 0));

        assertThat(refresher().refreshLists()).extracting(RefreshResult::message).containsExactly("Refused: 0 entries read");
    }

    // ---- clients

    @Test
    void clientsAreCopiedPageByPageAndOnlyWhenChanged() {
        when(fineract.listClients("a", 0, WatchlistRefresher.CLIENT_PAGE))
                .thenReturn(LongStream.rangeClosed(1, WatchlistRefresher.CLIENT_PAGE).mapToObj(id -> client(id, "Jane", BORN, 1L)).toList());
        when(fineract.listClients("a", WatchlistRefresher.CLIENT_PAGE, WatchlistRefresher.CLIENT_PAGE))
                .thenReturn(List.of(client(201, "Jane", BORN, 1L)));
        when(clients.findSubject(eq("a"), anyLong()))
                .thenAnswer(call -> Optional.of(new ScreeningSubject("a", call.getArgument(1), "Jane", BORN, PartyType.PERSON)));
        assertThat(refresher().syncClients()).isZero();
        verify(clients, never()).save(any(), any());

        when(fineract.listClients("a", 0, WatchlistRefresher.CLIENT_PAGE)).thenReturn(List.of(client(1, "Jane", BORN, null),
                client(2, "Janet", BORN, 1L), client(3, "Jane", null, 1L), client(4, "Jane", BORN, 2L)));
        assertThat(refresher().syncClients()).as("a new name, no date of birth any more, now a company").isEqualTo(3);

        final ArgumentCaptor<ClientEvent> saved = ArgumentCaptor.forClass(ClientEvent.class);
        verify(clients, times(3)).save(saved.capture(), eq(NOW));
        assertThat(saved.getAllValues()).extracting(ClientEvent::clientId).containsExactly(2L, 3L, 4L);
        verify(clients).clearDateOfBirth("a", 3L);
        verify(clients, times(1)).clearDateOfBirth(anyString(), anyLong());
    }

    private static ClientSummary client(long id, String name, LocalDate born, Long legalForm) {
        return new ClientSummary(id, name, null, null, null, name, born, null, legalForm, 1L);
    }

    @Test
    void oneTenantOutOfReachDoesNotStopTheNext() {
        when(fineract.listClients(eq("a"), anyInt(), anyInt())).thenThrow(new ResourceAccessException("refused"));
        when(fineract.listClients(eq("b"), anyInt(), anyInt())).thenReturn(List.of(client(1, "Jane", BORN, 1L)));

        assertThat(refresher().syncClients()).isEqualTo(1);
    }

    @Test
    void clientsAreNotCopiedWhenThatIsOff() {
        when(fineract.isEnabled()).thenReturn(false);
        assertThat(refresher().syncClients()).isZero();
        when(fineract.isEnabled()).thenReturn(true);
        settings.put("fraud.watchlist.sync-clients", "false");
        assertThat(refresher().syncClients()).isZero();

        verify(fineract, never()).listClients(anyString(), anyInt(), anyInt());
    }

    @Test
    void screeningGoesOnAfterAFullBatch() {
        final List<ScreeningSubject> full = LongStream.rangeClosed(1, WatchlistRefresher.SCREEN_BATCH)
                .mapToObj(id -> new ScreeningSubject("a", id, "Jane", null, PartyType.PERSON)).toList();
        final ScreeningSubject last = new ScreeningSubject("a", 900L, "Joseph", null, PartyType.PERSON);
        when(clients.findTenants()).thenReturn(List.of("a"));
        when(screening.screeningVersion("a")).thenReturn("v");
        when(clients.findDueForScreening("a", "v", Long.MIN_VALUE, WatchlistRefresher.SCREEN_BATCH)).thenReturn(full);
        when(clients.findDueForScreening("a", "v", 500L, WatchlistRefresher.SCREEN_BATCH)).thenReturn(List.of(last));
        when(screening.screenClient(any())).thenReturn(Optional.empty());
        when(screening.screenClient(last)).thenReturn(Optional.of(7L));

        assertThat(refresher().rescreen()).containsExactly(501, 1);
    }

    // ---- runs

    @Test
    void aSecondRunAtTheSameTimeIsSkipped() throws IOException {
        final WatchlistRefresher refresher = refresher();
        final WatchlistRefresher.RunSummary[] second = { new WatchlistRefresher.RunSummary(List.of(), 0, 0, 0) };
        final boolean[] running = new boolean[1];
        when(paid.fetch()).thenAnswer(call -> {
            running[0] = refresher.isRunning();
            second[0] = refresher.run();
            return list("v2", 4);
        });

        assertThat(refresher.run()).isNotNull();

        assertThat(running[0]).isTrue();
        assertThat(second[0]).isNull();
        assertThat(refresher.isRunning()).isFalse();
    }

    @Test
    void theNightlyRunFollowsTheSwitch() throws IOException {
        refresher().scheduledRun();
        verify(paid).fetch();

        settings.put("fraud.watchlist.enabled", "false");
        refresher().scheduledRun();
        refresher().loadMissingListsOnStartup();
        verify(paid, times(1)).fetch();
    }

    @Test
    void aListNeverLoadedIsLoadedAtStartup() throws IOException {
        stored(null, 0);
        when(clients.findTenants()).thenThrow(new IllegalStateException("only logged"));
        refresher().loadMissingListsOnStartup();
        verify(paid, timeout(5000)).fetch();
        verify(clients, timeout(5000)).findTenants();
    }

    @Test
    void nothingIsLoadedAtStartupWhenEveryListIsThereOrThatIsOff() {
        stored("v1", 4);
        refresher().loadMissingListsOnStartup();
        stored(null, 0);
        settings.put("fraud.watchlist.load-on-startup", "false");
        refresher().loadMissingListsOnStartup();

        verify(screening, never()).reloadIndex();
    }

    @Test
    void aManualRunIsStartedUnlessOneIsGoing() {
        final WatchlistRefresher run = mock(WatchlistRefresher.class);
        final WatchlistController controller = new WatchlistController(lists, screening, run);
        when(run.providers()).thenReturn(List.of(paid));
        when(run.run()).thenThrow(new IllegalStateException("only logged"));

        assertThat(controller.refresh().getStatusCode().value()).isEqualTo(202);
        verify(run, timeout(5000)).run();

        when(run.isRunning()).thenReturn(true);
        assertThat(controller.refresh().getStatusCode().value()).isEqualTo(409);
        assertThat(controller.status().running()).isTrue();
        assertThat(controller.status().providers()).containsExactly("PAID");
        verify(run, times(1)).run();
    }

    // ---- which lists there are

    @Test
    void onlyListsSwitchedOnWithAnAddressAreRead() {
        settings.put("fraud.watchlist.ofac.enabled", "false");
        settings.put("fraud.watchlist.ofac.url", "https://example.org/ofac.xml");
        settings.put("fraud.watchlist.un.url", " ");
        settings.put("fraud.watchlist.files.local", " list.csv ");
        settings.put("fraud.watchlist.files.empty", " ");

        final List<WatchlistProvider> read = new BuiltInWatchlistProviders(
                new Binder(new MapConfigurationPropertySource(settings)).bindOrCreate("fraud", FraudEngineProperties.class)).providers();

        assertThat(read).singleElement().isInstanceOfSatisfying(StreamWatchlistProvider.class, provider -> {
            assertThat(provider.source()).isEqualTo("LOCAL");
            assertThat(provider.location()).isEqualTo("list.csv");
        });
    }
}
