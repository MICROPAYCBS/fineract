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

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Reads a list from an https URL or a local file and parses it with one {@link ListParser}. The snapshot version is the
 * SHA-256 of the bytes read, so an unchanged list is recognised without comparing entries.
 */
public final class StreamWatchlistProvider implements WatchlistProvider {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(30);
    /** For the whole download, so a server that stops sending halfway cannot keep a watchlist run waiting forever. */
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(30);

    private final String source;
    private final String location;
    private final ListParser parser;
    private final HttpClient httpClient;
    private final Duration downloadTimeout;

    public StreamWatchlistProvider(String source, String location, ListParser parser, HttpClient httpClient) {
        this(source, location, parser, httpClient, DOWNLOAD_TIMEOUT);
    }

    StreamWatchlistProvider(String source, String location, ListParser parser, HttpClient httpClient, Duration downloadTimeout) {
        this.source = source;
        this.location = location;
        this.parser = parser;
        this.httpClient = httpClient;
        this.downloadTimeout = downloadTimeout;
    }

    public static HttpClient defaultHttpClient() {
        return HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    @Override
    public String source() {
        return source;
    }

    public String location() {
        return location;
    }

    @Override
    public WatchlistSnapshot fetch() throws IOException {
        if (!location.startsWith("https://") && !location.startsWith("http://")) {
            return read(Path.of(location.startsWith("file:") ? URI.create(location).getPath() : location));
        }
        final Path copy = Files.createTempFile("watchlist-", ".tmp");
        try {
            download(copy);
            return read(copy);
        } finally {
            Files.deleteIfExists(copy);
        }
    }

    private WatchlistSnapshot read(Path file) throws IOException {
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
        try (InputStream raw = Files.newInputStream(file); DigestInputStream in = new DigestInputStream(raw, digest)) {
            // Parsers may close what they read; the digest needs the stream to stay open until it is drained
            final List<WatchlistEntry> entries = parser.parse(source, new FilterInputStream(in) {

                @Override
                public void close() {
                    // Closed by the try-with-resources above
                }
            });
            // Drain anything the parser did not read so the digest covers the whole file
            in.transferTo(OutputStream.nullOutputStream());
            return new WatchlistSnapshot(source, HexFormat.of().formatHex(digest.digest()), entries);
        }
    }

    private void download(Path target) throws IOException {
        final HttpRequest request = HttpRequest.newBuilder(URI.create(location)).GET().build();
        final CompletableFuture<HttpResponse<Path>> download = httpClient.sendAsync(request,
                response -> response.statusCode() == 200 ? HttpResponse.BodySubscribers.ofFile(target)
                        : HttpResponse.BodySubscribers.replacing(target));
        try {
            final int status = download.get(downloadTimeout.toMillis(), TimeUnit.MILLISECONDS).statusCode();
            if (status != 200) {
                throw new IOException("Downloading " + source + " from " + location + " returned HTTP " + status);
            }
        } catch (TimeoutException e) {
            throw new IOException("Downloading " + source + " from " + location + " took longer than " + downloadTimeout, e);
        } catch (ExecutionException e) {
            throw new IOException("Downloading " + source + " from " + location + " failed: " + e.getCause(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while downloading " + source, e);
        } finally {
            download.cancel(true);
        }
    }
}
