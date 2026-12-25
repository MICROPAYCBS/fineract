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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

class StreamWatchlistProviderTest {

    private static final byte[] CSV = "uid,name\n1,Jane Doe\n2,John Roe\n".getBytes(StandardCharsets.UTF_8);

    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private StreamWatchlistProvider provider(Duration timeout, HttpHandler handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/list.csv", handler);
        server.createContext("/moved.csv", exchange -> {
            exchange.getResponseHeaders().add("Location", "/list.csv");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.start();
        return new StreamWatchlistProvider("LOCAL", "http://127.0.0.1:" + server.getAddress().getPort() + "/moved.csv", new CsvListParser(),
                StreamWatchlistProvider.defaultHttpClient(), timeout);
    }

    @Test
    void aDownloadedListIsTheSameAsTheFile(@TempDir Path dir) throws IOException {
        final WatchlistSnapshot downloaded = provider(Duration.ofSeconds(20), exchange -> {
            exchange.sendResponseHeaders(200, CSV.length);
            exchange.getResponseBody().write(CSV);
            exchange.close();
        }).fetch();
        final Path file = Files.write(dir.resolve("list.csv"), CSV);

        final WatchlistSnapshot read = new StreamWatchlistProvider("LOCAL", file.toString(), new CsvListParser(), null).fetch();

        assertThat(downloaded.entries()).extracting(WatchlistEntry::primaryName).containsExactly("Jane Doe", "John Roe");
        assertThat(downloaded).isEqualTo(read);
    }

    @Test
    void anErrorPageIsNotReadAsAList() throws IOException {
        final StreamWatchlistProvider provider = provider(Duration.ofSeconds(20), exchange -> {
            exchange.sendResponseHeaders(503, CSV.length);
            exchange.getResponseBody().write(CSV);
            exchange.close();
        });
        assertThatThrownBy(provider::fetch).isInstanceOf(IOException.class).hasMessageContaining("HTTP 503");
    }

    @Test
    @Timeout(30)
    void aDownloadThatStopsHalfwayIsGivenUp() throws IOException {
        final CountDownLatch end = new CountDownLatch(1);
        final StreamWatchlistProvider provider = provider(Duration.ofSeconds(1), exchange -> {
            exchange.sendResponseHeaders(200, CSV.length);
            exchange.getResponseBody().write(CSV, 0, 12);
            exchange.getResponseBody().flush();
            try {
                end.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });
        assertThatThrownBy(provider::fetch).isInstanceOf(IOException.class).hasMessageContaining("took longer");
        end.countDown();
    }

    @Test
    void aServerThatCannotBeReachedIsAnIoError() throws IOException {
        final StreamWatchlistProvider provider = provider(Duration.ofSeconds(20), exchange -> exchange.close());
        server.stop(0);
        assertThatThrownBy(provider::fetch).isInstanceOf(IOException.class).hasMessageContaining("failed");
    }
}
