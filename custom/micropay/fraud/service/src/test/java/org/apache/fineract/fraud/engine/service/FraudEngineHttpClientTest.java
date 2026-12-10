/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.engine.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.Response;
import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection;
import org.apache.fineract.fraud.engine.data.FraudEngineConnection.Source;
import org.apache.fineract.fraud.engine.exception.FraudEngineException;
import org.apache.fineract.fraud.engine.exception.FraudEngineExceptionMapper;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FraudEngineHttpClientTest {

    private static final String KEY = "engine-key-123";

    private final FraudEngineConnectionService connections = mock(FraudEngineConnectionService.class);
    private FakeFraudEngine engine;

    @BeforeEach
    void setUp() throws Exception {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
        engine = new FakeFraudEngine();
        when(connections.current()).thenReturn(new FraudEngineConnection(engine.baseUrl(), KEY, Source.SETTING));
    }

    @AfterEach
    void tearDown() {
        engine.close();
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aSuccessfulCallReturnsTheEngineJsonAndSendsTheKey() {
        engine.answer("GET /api/v1/stats", 200, "{\"total\":3}");
        assertEquals("{\"total\":3}", new FraudEngineHttpClient(connections).send("GET", "/api/v1/stats", "tenantId=default", null));
        assertEquals(KEY, engine.received().get(0).apiKey());
        assertEquals("tenantId=default", engine.received().get(0).query());
    }

    @Test
    void engineAnswersAreMappedToFineractErrors() {
        final FraudEngineHttpClient client = new FraudEngineHttpClient(connections);
        expect(503, "error.msg.fraud.engine.rejected", 401, "{}", client);
        expect(503, "error.msg.fraud.engine.rejected", 403, "{}", client);
        expect(404, "error.msg.fraud.engine.not.found", 404, "{}", client);
        expect(400, "error.msg.fraud.engine.bad.request", 400, "{\"detail\":\"bad sort\"}", client);
        expect(502, "error.msg.fraud.engine.failed", 500, "{}", client);
        expect(502, "error.msg.fraud.engine.failed", 409, "{}", client);
        expect(502, "error.msg.fraud.engine.failed", 200, "<html>proxy page</html>", client);
        expect(502, "error.msg.fraud.engine.failed", 200, "\"just a string\"", client);
    }

    @Test
    void withoutAnAddressOrKeyTheEngineIsUnconfigured() {
        when(connections.current()).thenReturn(new FraudEngineConnection(engine.baseUrl(), "", Source.SETTING));
        final FraudEngineException e = assertThrows(FraudEngineException.class,
                () -> new FraudEngineHttpClient(connections).send("GET", "/api/v1/stats", null, null));
        assertEquals(503, e.getHttpStatus());
        assertEquals("error.msg.fraud.engine.unconfigured", e.getGlobalisationMessageCode());
        assertEquals(0, engine.received().size());
    }

    @Test
    void anEngineThatCannotBeReachedFailsFastFor30Seconds() throws Exception {
        final HttpClient http = mock(HttpClient.class);
        when(http.send(any(), any())).thenThrow(new ConnectException("refused"));
        final AtomicLong clock = new AtomicLong();
        final FraudEngineHttpClient client = new FraudEngineHttpClient(connections, http, clock::get);

        assertUnreachable(client);
        assertUnreachable(client);
        verify(http, times(1)).send(any(), any());

        // another tenant has its own circuit
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(2L, "other", "Other", "Africa/Kampala", null));
        assertUnreachable(client);
        verify(http, times(2)).send(any(), any());

        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
        clock.addAndGet(TimeUnit.SECONDS.toNanos(31));
        @SuppressWarnings("unchecked")
        final HttpResponse<Object> ok = mock(HttpResponse.class);
        when(ok.statusCode()).thenReturn(200);
        when(ok.body()).thenReturn("[]");
        doReturn(ok).when(http).send(any(), any());
        assertEquals("[]", client.send("GET", "/api/v1/watchlist/sources", null, null));
    }

    @Test
    void theErrorJsonCarriesTheCodeAtTopLevelAndNeverTheAddressOrKey() {
        engine.answer("GET /api/v1/stats", 401, "{\"detail\":\"bad key " + KEY + "\"}");
        final FraudEngineException e = assertThrows(FraudEngineException.class,
                () -> new FraudEngineHttpClient(connections).send("GET", "/api/v1/stats", null, null));
        final Response response = new FraudEngineExceptionMapper().toResponse(e);
        assertEquals(503, response.getStatus());
        final ApiGlobalErrorResponse body = (ApiGlobalErrorResponse) response.getEntity();
        assertEquals("error.msg.fraud.engine.rejected", body.getUserMessageGlobalisationCode());
        assertEquals("503", body.getHttpStatusCode());
        assertEquals("error.msg.fraud.engine.rejected", body.getErrors().get(0).getUserMessageGlobalisationCode());
        final String json = body.toJson();
        assertFalse(json.contains(KEY));
        assertFalse(json.contains(engine.baseUrl()));
        assertFalse(json.contains("bad key"));
    }

    private void assertUnreachable(FraudEngineHttpClient client) {
        final FraudEngineException e = assertThrows(FraudEngineException.class,
                () -> client.send("GET", "/api/v1/watchlist/sources", null, null));
        assertEquals(503, e.getHttpStatus());
        assertEquals("error.msg.fraud.engine.unreachable", e.getGlobalisationMessageCode());
    }

    private void expect(int status, String code, int engineStatus, String engineBody, FraudEngineHttpClient client) {
        engine.answer("GET /api/v1/alerts", engineStatus, engineBody);
        final FraudEngineException e = assertThrows(FraudEngineException.class,
                () -> client.send("GET", "/api/v1/alerts", "tenantId=default", null));
        assertEquals(status, e.getHttpStatus(), "engine " + engineStatus);
        assertEquals(code, e.getGlobalisationMessageCode(), "engine " + engineStatus);
    }
}
