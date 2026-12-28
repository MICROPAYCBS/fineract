/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.platform.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.junit.jupiter.api.Test;

/**
 * Every command that the builder makes needs a permission that a changelog really creates: a misspelt one could be
 * given to nobody, and only a super user could use the command.
 */
class MicropayCommandWrapperBuilderTest {

    private static final Path REPOSITORY = Path.of("..", "..", "..", "..");

    /** Each command of the builder, by method name, made with ids of 7 and texts of "X". */
    private static Map<String, CommandWrapper> commands() throws ReflectiveOperationException {
        final Map<String, CommandWrapper> commands = new TreeMap<>();
        for (final Method method : MicropayCommandWrapperBuilder.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers()) || method.isSynthetic() || method.getName().startsWith("with")
                    || method.getReturnType() != MicropayCommandWrapperBuilder.class || "treasuryCommand".equals(method.getName())) {
                continue;
            }
            final Object[] arguments = Arrays.stream(method.getParameterTypes()).map(type -> type == String.class ? "X" : (Object) 7L)
                    .toArray();
            final MicropayCommandWrapperBuilder builder = new MicropayCommandWrapperBuilder().withClientId(7L);
            commands.put(method.getName(), ((MicropayCommandWrapperBuilder) method.invoke(builder, arguments)).build());
        }
        return commands;
    }

    private static String changelogs() throws IOException {
        final StringBuilder all = new StringBuilder();
        for (final Path root : List.of(REPOSITORY.resolve("custom/micropay"),
                REPOSITORY.resolve("fineract-provider/src/main/resources/db/changelog/tenant"))) {
            try (Stream<Path> files = Files.walk(root)) {
                for (final Path file : files.filter(f -> f.toString().endsWith(".xml") && f.toString().contains("changelog")
                        && f.toString().contains("src" + f.getFileSystem().getSeparator() + "main")).toList()) {
                    all.append(Files.readString(file)).append('\n');
                }
            }
        }
        return all.toString();
    }

    @Test
    void everyCommandHasAPermissionThatTheChangelogsCreate() throws Exception {
        final String changelogs = changelogs();
        final Map<String, CommandWrapper> commands = commands();

        final List<String> missing = commands.entrySet().stream()
                .filter(e -> !changelogs.contains('"' + e.getValue().taskPermissionName() + '"')
                        && !changelogs.contains("'" + e.getValue().taskPermissionName() + "'"))
                .map(e -> e.getKey() + ": " + e.getValue().taskPermissionName()).collect(Collectors.toList());

        assertThat(commands).hasSizeGreaterThan(100);
        assertThat(missing).isEmpty();
    }

    @Test
    void everyCommandHasACompleteAddress() throws Exception {
        assertThat(commands()).allSatisfy(
                (name, command) -> assertThat(command.getHref()).as(name).isNotBlank().startsWith("/").doesNotContain("null", "//"));
    }

    @Test
    void theIdsAndTheBodyArePassedOn() {
        final CommandWrapper command = new MicropayCommandWrapperBuilder().withLoanId(1L).withSavingsId(2L).withClientId(3L).withGroupId(4L)
                .withSubEntityId(5L).withJson("{\"a\":1}").treasuryCommand("TREASURYDEAL", "APPROVE", 6L, "/treasury/deals/6")
                .build("key-1");

        assertThat(command.getLoanId()).isEqualTo(1L);
        assertThat(command.getSavingsId()).isEqualTo(2L);
        assertThat(command.getClientId()).isEqualTo(3L);
        assertThat(command.getGroupId()).isEqualTo(4L);
        assertThat(command.subresourceId()).isEqualTo(5L);
        assertThat(command.getEntityId()).isEqualTo(6L);
        assertThat(command.getJson()).isEqualTo("{\"a\":1}");
        assertThat(command.getIdempotencyKey()).isEqualTo("key-1");
        assertThat(command.taskPermissionName()).isEqualTo("APPROVE_TREASURYDEAL");
        assertThat(new MicropayCommandWrapperBuilder().withNoJsonBody().createSector().build().getJson()).isNull();
    }
}
