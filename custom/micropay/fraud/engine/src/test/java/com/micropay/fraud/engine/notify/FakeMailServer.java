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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A mail server on a local port that accepts every message and keeps it.
 */
final class FakeMailServer implements AutoCloseable {

    record Mail(String from, List<String> recipients, String login, String content) {
    }

    private final ServerSocket socket;
    private final BlockingQueue<Mail> received = new LinkedBlockingQueue<>();

    FakeMailServer() throws IOException {
        socket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread.ofVirtual().start(this::accept);
    }

    int port() {
        return socket.getLocalPort();
    }

    Mail next(long seconds) throws InterruptedException {
        return received.poll(seconds, TimeUnit.SECONDS);
    }

    private void accept() {
        while (!socket.isClosed()) {
            try (Socket client = socket.accept()) {
                talk(client);
            } catch (IOException e) {
                // the test is over, or the client left
                continue;
            }
        }
    }

    private void talk(Socket client) throws IOException {
        final BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
        final PrintWriter out = new PrintWriter(client.getOutputStream(), false, StandardCharsets.UTF_8);
        String from = null;
        String login = null;
        final List<String> recipients = new ArrayList<>();
        reply(out, "220 test");
        String line;
        while ((line = in.readLine()) != null) {
            if (line.startsWith("EHLO")) {
                reply(out, "250-test\r\n250 AUTH PLAIN");
            } else if (line.startsWith("AUTH PLAIN")) {
                login = line.substring("AUTH PLAIN".length()).trim();
                reply(out, "235 ok");
            } else if (line.startsWith("DATA")) {
                reply(out, "354 go on");
                final StringBuilder content = new StringBuilder();
                while (!".".equals(line = in.readLine())) {
                    content.append(line).append('\n');
                }
                received.add(new Mail(from, List.copyOf(recipients), login, content.toString()));
                reply(out, "250 ok");
            } else if (line.startsWith("QUIT")) {
                reply(out, "221 bye");
                return;
            } else {
                if (line.startsWith("MAIL FROM:")) {
                    from = line.substring("MAIL FROM:".length());
                } else if (line.startsWith("RCPT TO:")) {
                    recipients.add(line.substring("RCPT TO:".length()));
                }
                reply(out, "250 ok");
            }
        }
    }

    private static void reply(PrintWriter out, String text) {
        out.print(text + "\r\n");
        out.flush();
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
