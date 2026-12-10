/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.UriInfo;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection.Source;
import org.apache.fineract.fraud.engine.exception.FraudEngineException;
import org.apache.fineract.fraud.engine.service.FakeFraudEngine;
import org.apache.fineract.fraud.engine.service.FraudEngineConnectionService;
import org.apache.fineract.fraud.engine.service.FraudEngineHttpClient;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;

class FraudEngineApiResourceTest {

    private static final String OWN_ALERT = "{\"id\":7,\"tenantId\":\"default\",\"status\":\"NEW\"}";
    private static final String OTHER_ALERT = "{\"id\":8,\"tenantId\":\"other\",\"status\":\"NEW\"}";

    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final FraudEngineConnectionService connections = mock(FraudEngineConnectionService.class);
    private FakeFraudEngine engine;
    private FraudEngineApiResource resource;

    @BeforeEach
    void setUp() throws Exception {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
        engine = new FakeFraudEngine().answer("GET /api/v1/alerts/7", 200, OWN_ALERT).answer("GET /api/v1/alerts/8", 200, OTHER_ALERT)
                .answer("PATCH /api/v1/alerts/7", 200, OWN_ALERT);
        when(connections.current()).thenReturn(new FraudEngineConnection(engine.baseUrl(), "k", Source.SETTING));
        resource = new FraudEngineApiResource(context, new FraudEngineHttpClient(connections));
        signedIn("ALL_FUNCTIONS");
    }

    @AfterEach
    void tearDown() {
        engine.close();
        ThreadLocalContextUtil.reset();
    }

    @Test
    void anAlertOfTheTenantIsPassedThrough() {
        assertEquals(OWN_ALERT, resource.getAlert(7L));
    }

    @Test
    void anAlertOfAnotherTenantIsNotFound() {
        final FraudEngineException e = assertThrows(FraudEngineException.class, () -> resource.getAlert(8L));
        assertEquals(404, e.getHttpStatus());
        assertEquals("error.msg.fraud.engine.not.found", e.getGlobalisationMessageCode());

        assertThrows(FraudEngineException.class, () -> resource.updateAlert(8L, "{\"status\":\"CLOSED\"}"));
        assertTrue(engine.received().stream().noneMatch(r -> "PATCH".equals(r.method())), "another tenant's alert is never changed");
    }

    @Test
    void anAlertUpdateIsAPatchBySignedInUser() {
        resource.updateAlert(7L, "{\"status\":\"IN_REVIEW\",\"note\":\"Calling\",\"actor\":\"someone-else\"}");
        final var patch = engine.received().stream().filter(r -> "PATCH".equals(r.method())).findFirst().orElseThrow();
        assertEquals("/api/v1/alerts/7", patch.path());
        final JsonObject sent = JsonParser.parseString(patch.body()).getAsJsonObject();
        assertEquals("IN_REVIEW", sent.get("status").getAsString());
        assertEquals("analyst", sent.get("actor").getAsString());
    }

    @Test
    void theTenantComesFromFineractAndOnlyKnownParametersAreForwarded() {
        engine.answer("GET /api/v1/alerts", 200, "{\"items\":[],\"total\":0}");
        resource.listAlerts(uri(Map.of("status", List.of("NEW"), "assignedTo", List.of("jane doe"))));
        final String query = engine.received().get(0).query();
        assertTrue(query.startsWith("tenantId=default"), query);
        assertTrue(query.contains("status=NEW"), query);
        assertTrue(query.contains("assignedTo=jane+doe"), query);

        assertThrows(UnsupportedParameterException.class, () -> resource.listAlerts(uri(Map.of("tenantId", List.of("other")))));
        assertThrows(UnsupportedParameterException.class, () -> resource.stats(uri(Map.of("limit", List.of("5")))));
    }

    @Test
    void aWatchlistRunAlreadyGoingIsReportedAsRunning() {
        engine.answer("POST /api/v1/watchlist/refresh", 409, "{\"running\":true}");
        assertEquals("{\"status\":\"running\"}", resource.refreshWatchlist());
        engine.answer("POST /api/v1/watchlist/refresh", 202, "{\"running\":true}");
        assertEquals("{\"status\":\"started\"}", resource.refreshWatchlist());
        engine.answer("POST /api/v1/watchlist/refresh", 401, "{}");
        assertEquals("error.msg.fraud.engine.rejected",
                assertThrows(FraudEngineException.class, () -> resource.refreshWatchlist()).getGlobalisationMessageCode());
    }

    @Test
    void theRulesStatusIsForTheTenant() {
        engine.answer("GET /api/v1/rules/status", 200, "[{\"tenantId\":\"default\"}]");
        assertEquals("[{\"tenantId\":\"default\"}]", resource.rulesStatus());
        assertEquals("tenantId=default", engine.received().get(0).query());
    }

    @Test
    void readAllIsEnoughToReadButNotToChange() {
        signedIn("ALL_FUNCTIONS_READ");
        assertEquals(OWN_ALERT, resource.getAlert(7L));
        assertThrows(NoAuthorizationException.class, () -> resource.updateAlert(7L, "{\"status\":\"CLOSED\"}"));
        assertThrows(NoAuthorizationException.class, () -> resource.refreshWatchlist());
        assertThrows(NoAuthorizationException.class, () -> resource.refreshRules());
        assertTrue(engine.received().stream().noneMatch(r -> !"GET".equals(r.method())));
    }

    @Test
    void permissionIsCheckedBeforeTheEngineIsCalled() {
        signedIn("READ_CLIENT");
        assertThrows(NoAuthorizationException.class, () -> resource.getAlert(7L));
        assertEquals(0, engine.received().size());
    }

    @Test
    void belongsToTenantNeedsAMatchingTenantId() {
        assertTrue(FraudEngineApiResource.belongsToTenant(JsonParser.parseString(OWN_ALERT).getAsJsonObject(), "default"));
        assertEquals(false, FraudEngineApiResource.belongsToTenant(new JsonObject(), "default"));
        assertEquals(Set.of("from", "to"), FraudEngineApiResource.STATS_PARAMS);
    }

    private void signedIn(String code) {
        final Role role = new Role("role", "test role");
        final int split = code.indexOf('_');
        role.updatePermission(new Permission("test", code.substring(split + 1), code.substring(0, split)), true);
        final AppUser user = new AppUser(null, new User("analyst", "password", List.of()), Set.of(role), "analyst@example.test", "Ana",
                "Lyst", null, false, false);
        when(context.authenticatedUser()).thenReturn(user);
    }

    private static UriInfo uri(Map<String, List<String>> parameters) {
        final UriInfo uriInfo = mock(UriInfo.class);
        final MultivaluedHashMap<String, String> map = new MultivaluedHashMap<>();
        map.putAll(parameters);
        when(uriInfo.getQueryParameters()).thenReturn(map);
        return uriInfo;
    }
}
