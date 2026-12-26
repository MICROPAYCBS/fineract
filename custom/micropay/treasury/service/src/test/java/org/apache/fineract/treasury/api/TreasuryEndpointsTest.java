/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.QueryParam;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.UnrecognizedQueryParamException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.util.ReflectionUtils;

/**
 * Every treasury endpoint: a read is refused without its permission before anything is looked up, and every change is a
 * command whose permission the changelogs really create (a misspelt one could be given to nobody).
 */
class TreasuryEndpointsTest {

    private static final Pattern CODE = Pattern.compile("[A-Z]+_TREASURY[A-Z]*");

    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private final AppUser user = mock(AppUser.class);
    private final List<CommandWrapper> sent = new ArrayList<>();
    private final Set<String> readPermissions = new TreeSet<>();
    private boolean serviceCalled;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 15))));
        when(this.context.authenticatedUser()).thenReturn(this.user);
        when(this.user.hasNotPermissionForAnyOf(any(String[].class))).thenReturn(true);
        when(this.commands.logCommandSource(any())).thenAnswer(call -> {
            this.sent.add(call.getArgument(0));
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest
    @ValueSource(classes = { TreasuryAccountApiResource.class, TreasuryAgentFloatApiResource.class, TreasuryContextApiResource.class,
            TreasuryDealApiResource.class, TreasuryFxApiResource.class, TreasuryHoldingApiResource.class, TreasuryLimitApiResource.class,
            TreasuryLiquidityApiResource.class, TreasuryReconciliationApiResource.class, TreasurySetupApiResource.class,
            TreasuryStressApiResource.class, TreasuryTransferApiResource.class, TreasuryTrustApiResource.class })
    void everyEndpointIsGuarded(final Class<?> type) throws Exception {
        final Object api = resource(type);
        final Set<String> known = permissions();
        for (final Method method : endpoints(type, GET.class)) {
            if ("pendingCommands".equals(method.getName())) {
                continue; // a user's own waiting requests: no permission needed
            }
            doThrow(new NoAuthorizationException("refused")).when(this.user).validateHasReadPermission(any());
            this.serviceCalled = false;
            assertThrows(NoAuthorizationException.class, () -> call(api, method, null), type.getSimpleName() + "." + method.getName());
            assertThat(this.serviceCalled).as(method.getName() + " looked something up first").isFalse();
            doAnswer(call -> this.readPermissions.add("READ_" + call.getArgument(0))).when(this.user).validateHasReadPermission(any());
            if (!"template".equals(method.getName())) {
                call(api, method, null);
            }
        }
        assertThat(known).containsAll(this.readPermissions);

        for (final Class<? extends Annotation> verb : List.of(POST.class, PUT.class, DELETE.class)) {
            for (final Method method : endpoints(type, verb)) {
                if (Set.of("uploadStatement", "previewDeal").contains(method.getName())) {
                    continue; // below
                }
                for (final String step : steps(api, method)) {
                    this.sent.clear();
                    call(api, method, step);
                    assertThat(this.sent).as(method.getName()).hasSize(1);
                    final CommandWrapper command = this.sent.get(0);
                    assertThat(known).as(type.getSimpleName() + "." + method.getName() + " " + step)
                            .contains(command.getTaskPermissionName());
                    assertThat(command.getHref()).startsWith("/treasury/");
                    assertThat(command.getJson()).isNotBlank();
                }
            }
        }
    }

    @Test
    void anUploadedStatementBecomesAnImportCommand() {
        final TreasuryReconciliationApiResource api = (TreasuryReconciliationApiResource) resource(TreasuryReconciliationApiResource.class);
        api.uploadStatement(new ByteArrayInputStream("a,b".getBytes(StandardCharsets.UTF_8)), null, 4L, "CSV", "100.50", " ");
        final var json = JsonParser.parseString(this.sent.get(0).getJson()).getAsJsonObject();
        assertThat(json.get("treasuryAccountId").getAsLong()).isEqualTo(4);
        assertThat(json.get("openingBalance").getAsBigDecimal()).isEqualByComparingTo("100.5");
        assertThat(json.has("closingBalance")).isFalse();
        assertThat(this.sent.get(0).getJson()).contains("YSxi");
        assertThrows(RuntimeException.class,
                () -> api.uploadStatement(new ByteArrayInputStream(new byte[] { 1 }), null, null, "CSV", "abc", null));
    }

    @Test
    void aRunTakesItsScopeFromTheQueryOrTheBody() {
        final TreasuryLiquidityApiResource api = (TreasuryLiquidityApiResource) resource(TreasuryLiquidityApiResource.class);
        api.createRun("stress", "2026-12-01", " UGX ", 2L, 3L, 4L, null, 5L, 6L, null, "{\"currencyCode\":\"USD\"}");
        assertThat(JsonParser.parseString(this.sent.get(0).getJson())).isEqualTo(JsonParser
                .parseString("{'currencyCode':'UGX','type':'stress','asOfDate':'2026-12-01','officeId':2,'ruleSetId':3,'assumptionSetId':4,"
                        + "'sourceRunId':6,'scenarioId':5}"));
        api.createRun(null, null, null, null, null, null, 9L, null, 6L, "200", null);
        assertThat(JsonParser.parseString(this.sent.get(1).getJson()))
                .isEqualTo(JsonParser.parseString("{'sourceRunId':9,'shocks':'200'}"));
        assertThrows(RuntimeException.class, () -> api.createRun(null, null, null, null, null, null, null, null, null, null, "[]"));
    }

    /**
     * The values the endpoint takes for {@code ?command=}, as it lists them itself when given another; null when it has
     * none.
     */
    private static List<String> steps(final Object api, final Method method) throws Exception {
        if (Arrays.stream(method.getParameters()).noneMatch(TreasuryEndpointsTest::isCommand)) {
            return Arrays.asList((String) null);
        }
        final UnrecognizedQueryParamException refused = assertThrows(UnrecognizedQueryParamException.class,
                () -> call(api, method, "bogus"), method.getName());
        return Arrays.stream(refused.getSupportedParams()).map(String::valueOf).flatMap(s -> Stream.of(s.split(",\\s*"))).toList();
    }

    private static boolean isCommand(final Parameter parameter) {
        final QueryParam query = parameter.getAnnotation(QueryParam.class);
        return query != null && "command".equals(query.value());
    }

    private static Object call(final Object api, final Method method, final String step) throws Exception {
        final Object[] args = Arrays.stream(method.getParameters()).map(p -> {
            if (isCommand(p)) {
                return step;
            }
            final QueryParam query = p.getAnnotation(QueryParam.class);
            if (query != null) {
                return p.getType() == Long.class ? (Object) 7L : p.getType() == String.class ? text(query.value()) : null;
            }
            return p.getType() == Long.class ? 7L
                    : p.getType() == String.class
                            ? (p.getAnnotations().length > 0 && p.getAnnotation(jakarta.ws.rs.PathParam.class) != null ? "X" : "{}")
                            : null;
        }).toArray();
        return ReflectionUtils.invokeMethod(method, api, args); // throws what the endpoint throws
    }

    private static String text(final String name) {
        final String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("date") || lower.endsWith("from") || lower.endsWith("to") || "asof".equals(lower) ? "2026-12-01"
                : lower.startsWith("currency") ? "UGX" : "X";
    }

    private static List<Method> endpoints(final Class<?> type, final Class<? extends Annotation> verb) {
        return Arrays.stream(type.getDeclaredMethods()).filter(m -> m.isAnnotationPresent(verb)).toList();
    }

    private Object resource(final Class<?> type) {
        final var constructor = type.getConstructors()[0];
        final Object[] args = Arrays.stream(constructor.getParameterTypes()).map(p -> {
            if (p == PlatformSecurityContext.class) {
                return this.context;
            }
            return p == PortfolioCommandSourceWritePlatformService.class ? this.commands : mock(p, call -> {
                this.serviceCalled = true;
                return Mockito.RETURNS_DEEP_STUBS.answer(call);
            });
        }).toArray();
        try {
            return constructor.newInstance(args);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The treasury permissions that the module's changelogs insert. */
    private static Set<String> permissions() throws IOException {
        try (Stream<Path> files = Files.list(Path.of("..", "starter", "src", "main", "resources", "db", "custom-changelog"))) {
            final Set<String> codes = new TreeSet<>();
            for (final Path file : files.toList()) {
                codes.addAll(CODE.matcher(Files.readString(file)).results().map(r -> r.group()).collect(Collectors.toSet()));
            }
            return codes;
        }
    }
}
