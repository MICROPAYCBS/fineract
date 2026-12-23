/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.privacy.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.micropay.fineract.privacy.mask.PiiMasker;
import com.micropay.fineract.privacy.mask.PrivacyItem;
import com.micropay.fineract.privacy.service.PrivacyAccessLogService;
import com.micropay.fineract.privacy.service.PrivacyAccessService;
import com.micropay.fineract.privacy.service.PrivacySettings;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.WriterInterceptorContext;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The three privacy filters, run in the order Jersey runs them over one request: {@link PrivacyRequestFilter} notes
 * what is read and refuses writes of masked values, {@link PrivacyResponseFilter} decides whether the user sees the
 * client and withholds files, and {@link PrivacyWriterInterceptor} masks the body. The request properties they share
 * are kept in one map, as Jersey keeps them.
 */
@ExtendWith(MockitoExtension.class)
class PrivacyFiltersTest {

    private static final long USER_ID = 7L;
    private static final long CLIENT_ID = 21L;
    private static final String MOBILE = "0772123456";
    private static final String CLIENT_BODY = "{\"id\":21,\"displayName\":\"Jane Doe\",\"mobileNo\":\"" + MOBILE + "\"}";

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private PrivacyAccessService accessService;
    @Mock
    private PrivacyAccessLogService accessLog;

    private PrivacySettings settings;
    private PrivacyRequestFilter requestFilter;
    private PrivacyResponseFilter responseFilter;
    private PrivacyWriterInterceptor writerInterceptor;
    private AppUser user;

    @BeforeEach
    void setUp() {
        this.settings = settings(true);
        this.requestFilter = new PrivacyRequestFilter(this.settings, this.context, this.accessService);
        this.responseFilter = new PrivacyResponseFilter(this.accessService, this.accessLog);
        this.writerInterceptor = new PrivacyWriterInterceptor(this.settings, this.accessService, this.accessLog);
        this.user = mock(AppUser.class);
        lenient().when(this.user.getId()).thenReturn(USER_ID);
        lenient().when(this.context.getAuthenticatedUserIfPresent()).thenReturn(this.user);
    }

    private static PrivacySettings settings(final boolean enabled) {
        return new PrivacySettings(enabled, 15, 15, "dt_next_of_kin.phone", "(?i).*(mobile|phone|e-?mail|birth).*", "", "", 10);
    }

    /** One request through the filters: its properties, request, response and body. */
    private final class Exchange {

        private final Map<String, Object> properties = new HashMap<>();
        private final ContainerRequestContext request = mock(ContainerRequestContext.class);
        private final ContainerResponseContext response = mock(ContainerResponseContext.class);
        private final WriterInterceptorContext writer = mock(WriterInterceptorContext.class);
        private final MultivaluedMap<String, Object> responseHeaders = new MultivaluedHashMap<>();
        private final MultivaluedMap<String, Object> writerHeaders = new MultivaluedHashMap<>();
        private final ByteArrayOutputStream sent = new ByteArrayOutputStream();
        private OutputStream current = this.sent;
        private InputStream entity;
        private int status = 200;
        private MediaType bodyType = MediaType.APPLICATION_JSON_TYPE;
        private String body;

        Exchange(final String method, final String path) {
            final UriInfo uri = mock(UriInfo.class);
            lenient().when(uri.getPath()).thenReturn(path);
            lenient().when(uri.getQueryParameters()).thenReturn(new MultivaluedHashMap<>());
            lenient().when(this.request.getUriInfo()).thenReturn(uri);
            lenient().when(this.request.getMethod()).thenReturn(method);
            lenient().when(this.request.getMediaType()).thenReturn(MediaType.APPLICATION_JSON_TYPE);
            lenient().when(this.request.getProperty(anyString())).thenAnswer(a -> this.properties.get(a.<String>getArgument(0)));
            lenient().doAnswer(a -> this.properties.put(a.getArgument(0), a.getArgument(1))).when(this.request).setProperty(anyString(),
                    any());
            lenient().when(this.request.getEntityStream()).thenAnswer(a -> this.entity);
            lenient().doAnswer(a -> this.entity = a.getArgument(0)).when(this.request).setEntityStream(any());

            lenient().when(this.response.getStatus()).thenAnswer(a -> this.status);
            lenient().doAnswer(a -> this.status = a.<Integer>getArgument(0)).when(this.response).setStatus(anyInt());
            lenient().when(this.response.getHeaders()).thenReturn(this.responseHeaders);

            lenient().when(this.writer.getProperty(anyString())).thenAnswer(a -> this.properties.get(a.<String>getArgument(0)));
            lenient().when(this.writer.getMediaType()).thenAnswer(a -> this.bodyType);
            lenient().when(this.writer.getHeaders()).thenReturn(this.writerHeaders);
            lenient().when(this.writer.getOutputStream()).thenAnswer(a -> this.current);
            lenient().doAnswer(a -> this.current = a.getArgument(0)).when(this.writer).setOutputStream(any());
            try {
                lenient().doAnswer(a -> {
                    this.current.write(this.body.getBytes(StandardCharsets.UTF_8));
                    return null;
                }).when(this.writer).proceed();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            this.writerHeaders.add(HttpHeaders.CONTENT_LENGTH, "123");
        }

        Exchange query(final String name, final String value) {
            this.request.getUriInfo().getQueryParameters().add(name, value);
            return this;
        }

        Exchange header(final String name, final String value) {
            lenient().when(this.request.getHeaderString(name)).thenReturn(value);
            return this;
        }

        Exchange sending(final String json) {
            this.entity = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
            return this;
        }

        Exchange status(final int value) {
            this.status = value;
            return this;
        }

        Exchange type(final MediaType value) {
            this.bodyType = value;
            return this;
        }

        /** Runs the request filter only. */
        Exchange request() throws IOException {
            PrivacyFiltersTest.this.requestFilter.filter(this.request);
            return this;
        }

        /** Runs all three filters, the resource answering with the body; returns what the client receives. */
        String respond(final String resourceBody) throws IOException {
            this.body = resourceBody;
            PrivacyFiltersTest.this.requestFilter.filter(this.request);
            PrivacyFiltersTest.this.responseFilter.filter(this.request, this.response);
            if (this.status == 200) {
                PrivacyFiltersTest.this.writerInterceptor.aroundWriteTo(this.writer);
            }
            return this.sent.toString(StandardCharsets.UTF_8);
        }

        PrivacyRequestState state() {
            return (PrivacyRequestState) this.properties.get(PrivacyRequestState.PROPERTY);
        }

        Object property(final String name) {
            return this.properties.get(name);
        }

        String sentEntity() throws IOException {
            return new String(this.entity.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static JsonObject json(final String body) {
        return JsonParser.parseString(body).getAsJsonObject();
    }

    private void seesAll(final boolean value) {
        when(this.accessService.seesAllPersonalData(this.user)).thenReturn(value);
    }

    private void revealed(final long clientId) {
        lenient().when(this.accessService.revealedUntil(USER_ID, clientId)).thenReturn(LocalDateTime.of(2026, 12, 23, 12, 0));
    }

    private void verifyLogged(final Long clientId, final PrivacyItem item, final String detail, final boolean masked) {
        verify(this.accessLog).record(eq(USER_ID), eq(clientId), eq(item), eq(detail), eq(masked), any(), any());
    }

    // ---- reads: who sees what

    @Test
    void clientIsMaskedForAUserWithoutTheRight() throws IOException {
        seesAll(false);

        final Exchange exchange = new Exchange("GET", "v1/clients/21");
        final JsonObject sent = json(exchange.respond(CLIENT_BODY));

        assertThat(sent.get("mobileNo").getAsString()).isNotEqualTo(MOBILE).endsWith("3456");
        assertThat(PiiMasker.isMasked(sent.get("mobileNo").getAsString())).isTrue();
        assertThat(sent.get("displayName").getAsString()).isEqualTo("Jane Doe");
        assertThat(exchange.writerHeaders).doesNotContainKey(HttpHeaders.CONTENT_LENGTH);
        verifyLogged(CLIENT_ID, PrivacyItem.PROFILE, null, true);
    }

    @Test
    void clientIsShownInFullToAUserWithTheRight() throws IOException {
        seesAll(true);

        final Exchange exchange = new Exchange("GET", "v1/clients/21");

        assertThat(exchange.respond(CLIENT_BODY)).isEqualTo(CLIENT_BODY);
        assertThat(exchange.property(PrivacyRequestState.PROCESS_PROPERTY)).isEqualTo(false);
        verifyLogged(CLIENT_ID, PrivacyItem.PROFILE, null, false);
        verify(this.accessService, never()).revealedUntil(anyLong(), anyLong());
    }

    @Test
    void clientIsShownInFullWhileARevealLasts() throws IOException {
        seesAll(false);
        revealed(CLIENT_ID);

        assertThat(new Exchange("GET", "v1/clients/21").respond(CLIENT_BODY)).isEqualTo(CLIENT_BODY);
        verifyLogged(CLIENT_ID, PrivacyItem.PROFILE, null, false);
    }

    @Test
    void aRevealOfAnotherClientDoesNotCount() throws IOException {
        seesAll(false);
        revealed(99L);

        assertThat(new Exchange("GET", "v1/clients/21").respond(CLIENT_BODY)).doesNotContain(MOBILE);
    }

    @Test
    void identifiersOfAClientAreMaskedAtAnyDepth() throws IOException {
        seesAll(false);
        final String body = "[{\"id\":5,\"documentKey\":\"CM90012345ABCD\",\"documentType\":{\"name\":\"National ID\"}}]";

        final String sent = new Exchange("GET", "v1/clients/21/identifiers").respond(body);

        assertThat(sent).doesNotContain("CM90012345ABCD").contains("National ID");
        verifyLogged(CLIENT_ID, PrivacyItem.IDENTIFIERS, null, true);
    }

    @Test
    void clientByExternalIdIsMaskedByTheIdInTheBody() throws IOException {
        seesAll(false);

        final Exchange exchange = new Exchange("GET", "v1/clients/external-id/ext-21");
        final String sent = exchange.respond(CLIENT_BODY);

        assertThat(sent).doesNotContain(MOBILE);
        assertThat(exchange.property(PrivacyRequestState.PROCESS_PROPERTY)).isEqualTo(true);
        // logged once, by the interceptor, once the body has named the client
        verify(this.accessLog).record(eq(USER_ID), eq(CLIENT_ID), eq(PrivacyItem.PROFILE), isNull(), eq(true), any(), any());
    }

    @Test
    void clientByExternalIdIsShownWhenThatClientIsRevealed() throws IOException {
        seesAll(false);
        revealed(CLIENT_ID);

        assertThat(new Exchange("GET", "v1/clients/external-id/ext-21").respond(CLIENT_BODY)).isEqualTo(CLIENT_BODY);
        verifyLogged(CLIENT_ID, PrivacyItem.PROFILE, null, false);
    }

    @Test
    void clientByExternalIdWithoutAnIdInTheBodyIsMasked() throws IOException {
        seesAll(false);

        final String sent = new Exchange("GET", "v1/clients/external-id/ext-21").respond("{\"mobileNo\":\"" + MOBILE + "\"}");

        assertThat(sent).doesNotContain(MOBILE);
        verifyNoInteractions(this.accessLog);
    }

    @Test
    void clientListMasksEveryClientExceptThoseRevealed() throws IOException {
        seesAll(false);
        when(this.accessService.revealedClients(eq(USER_ID), any())).thenReturn(Set.of(22L));
        final String body = "{\"totalFilteredRecords\":2,\"pageItems\":[{\"id\":21,\"mobileNo\":\"0772000021\"},"
                + "{\"id\":22,\"mobileNo\":\"0772000022\"},{\"mobileNo\":\"0772000023\"}]}";

        final String sent = new Exchange("GET", "v1/clients").respond(body);

        assertThat(sent).doesNotContain("0772000021").contains("0772000022").doesNotContain("0772000023");
        final ArgumentCaptor<List<Long>> ids = listCaptor();
        verify(this.accessService).revealedClients(eq(USER_ID), ids.capture());
        assertThat(ids.getValue()).containsExactly(21L, 22L);
        verifyNoInteractions(this.accessLog);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static ArgumentCaptor<List<Long>> listCaptor() {
        return (ArgumentCaptor) ArgumentCaptor.forClass(List.class);
    }

    @Test
    void clientListIsNotTouchedForAUserWithTheRight() throws IOException {
        seesAll(true);
        final String body = "[{\"id\":21,\"mobileNo\":\"0772000021\"}]";

        assertThat(new Exchange("GET", "v1/clients").respond(body)).isEqualTo(body);
        verify(this.accessService, never()).revealedClients(anyLong(), any());
    }

    @Test
    void personalColumnsOfAClientDatatableAreMasked() throws IOException {
        seesAll(false);
        when(this.accessService.isClientDatatable("dt_next_of_kin")).thenReturn(true);
        final String body = "[{\"client_id\":21,\"name\":\"John\",\"phone\":\"0772999888\"}]";

        final String sent = new Exchange("GET", "v1/datatables/dt_next_of_kin/21").respond(body);

        assertThat(sent).doesNotContain("0772999888").contains("John");
        verifyLogged(CLIENT_ID, PrivacyItem.DATATABLE, "dt_next_of_kin", true);
    }

    @Test
    void datatableOfAnotherEntityIsLeftAlone() throws IOException {
        when(this.accessService.isClientDatatable("dt_loan_extra")).thenReturn(false);
        final String body = "[{\"loan_id\":21,\"phone\":\"0772999888\"}]";

        final Exchange exchange = new Exchange("GET", "v1/datatables/dt_loan_extra/21");

        assertThat(exchange.respond(body)).isEqualTo(body);
        assertThat(exchange.state()).isNull();
        verifyNoInteractions(this.accessLog);
    }

    @Test
    void personalColumnsOfAReportAreMaskedAndTheViewLogged() throws IOException {
        seesAll(false);
        final String body = "{\"columnHeaders\":[{\"columnName\":\"Client\"},{\"columnName\":\"Mobile No\"}],"
                + "\"data\":[{\"row\":[\"Jane\",\"0772123456\"]}]}";

        final String sent = new Exchange("GET", "v1/runreports/ClientListing").respond(body);

        assertThat(sent).doesNotContain(MOBILE).contains("Jane");
        verifyLogged(null, PrivacyItem.PII_REPORT, "ClientListing", true);
    }

    @Test
    void reportIsShownInFullToAUserWithTheRightButTheViewIsStillLogged() throws IOException {
        seesAll(true);
        final String body = "{\"columnHeaders\":[{\"columnName\":\"Mobile No\"}],\"data\":[{\"row\":[\"0772123456\"]}]}";

        assertThat(new Exchange("GET", "v1/runreports/ClientListing").respond(body)).isEqualTo(body);
        verifyLogged(null, PrivacyItem.PII_REPORT, "ClientListing", false);
    }

    @Test
    void reportWithoutPersonalColumnsIsNotLogged() throws IOException {
        seesAll(false);
        final String body = "{\"columnHeaders\":[{\"columnName\":\"Branch\"}],\"data\":[{\"row\":[\"Head Office\"]}]}";

        assertThat(new Exchange("GET", "v1/runreports/BranchList").respond(body)).isEqualTo(body);
        verifyNoInteractions(this.accessLog);
    }

    @Test
    void reportParameterListsAreNotTracked() throws IOException {
        final Exchange exchange = new Exchange("GET", "v1/runreports/ClientListing").query("parameterType", "true").request();

        assertThat(exchange.state()).isNull();
    }

    @Test
    void csvReportHasItsPersonalColumnsMasked() throws IOException {
        seesAll(false);
        final String csv = "Client,Mobile No\nJane,0772123456\n";

        final String sent = new Exchange("GET", "v1/runreports/ClientListing").type(new MediaType("text", "csv")).respond(csv);

        assertThat(sent).doesNotContain(MOBILE).contains("Jane");
        verifyLogged(null, PrivacyItem.PII_REPORT, "ClientListing (CSV)", true);
    }

    @Test
    void photoIsWithheldFromAUserWithoutTheRight() throws IOException {
        seesAll(false);

        final Exchange exchange = new Exchange("GET", "v1/clients/21/images");
        exchange.responseHeaders.add(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=photo.png");
        exchange.respond("not reached");

        assertThat(exchange.status).isEqualTo(Response.Status.FORBIDDEN.getStatusCode());
        assertThat(exchange.responseHeaders).doesNotContainKey(HttpHeaders.CONTENT_DISPOSITION);
        final ArgumentCaptor<Object> entity = ArgumentCaptor.forClass(Object.class);
        verify(exchange.response).setEntity(entity.capture(), any(), eq(MediaType.APPLICATION_JSON_TYPE));
        assertThat(json((String) entity.getValue()).get("userMessageGlobalisationCode").getAsString())
                .isEqualTo("error.msg.privacy.pii.hidden");
    }

    @Test
    void photoIsSentUnchangedWhileARevealLasts() throws IOException {
        seesAll(false);
        revealed(CLIENT_ID);

        final Exchange exchange = new Exchange("GET", "v1/clients/21/images").type(MediaType.TEXT_PLAIN_TYPE);

        assertThat(exchange.respond("data:image/png;base64,AAAA")).isEqualTo("data:image/png;base64,AAAA");
        assertThat(exchange.status).isEqualTo(200);
        verifyLogged(CLIENT_ID, PrivacyItem.PHOTO, null, false);
    }

    @Test
    void identifierDocumentFileIsWithheldUsingTheIdentifiersClient() throws IOException {
        seesAll(false);
        when(this.accessService.clientOfIdentifier(5L)).thenReturn(CLIENT_ID);

        final Exchange exchange = new Exchange("GET", "v1/client_identifiers/5/documents/9/attachment");
        exchange.respond("not reached");

        assertThat(exchange.state().target().clientId()).isEqualTo(CLIENT_ID);
        assertThat(exchange.status).isEqualTo(403);
        verify(this.accessService).revealedUntil(USER_ID, CLIENT_ID);
    }

    @Test
    void identifierDocumentOfAnUnknownIdentifierIsNotTracked() throws IOException {
        when(this.accessService.clientOfIdentifier(5L)).thenReturn(null);

        final Exchange exchange = new Exchange("GET", "v1/client_identifiers/5/documents/9/attachment").request();

        assertThat(exchange.state()).isNull();
    }

    // ---- reads: when nothing happens

    @Test
    void disabledPrivacyTracksNothing() throws IOException {
        this.requestFilter = new PrivacyRequestFilter(settings(false), this.context, this.accessService);

        final Exchange exchange = new Exchange("GET", "v1/clients/21");

        assertThat(exchange.respond(CLIENT_BODY)).isEqualTo(CLIENT_BODY);
        assertThat(exchange.state()).isNull();
        verifyNoInteractions(this.accessService, this.accessLog);
    }

    @Test
    void pathsWithoutPersonalDataAreNotTracked() throws IOException {
        final String body = "{\"id\":1,\"name\":\"Head Office\"}";
        final Exchange exchange = new Exchange("GET", "v1/offices/1");

        assertThat(exchange.respond(body)).isEqualTo(body);
        assertThat(exchange.state()).isNull();
        verifyNoInteractions(this.accessService);
    }

    @Test
    void unauthenticatedRequestsAreNotTracked() throws IOException {
        when(this.context.getAuthenticatedUserIfPresent()).thenReturn(null);

        assertThat(new Exchange("GET", "v1/clients/21").request().state()).isNull();
    }

    @Test
    void failedResponsesAreNeitherMaskedNorLogged() throws IOException {
        seesAll(false);

        final Exchange exchange = new Exchange("GET", "v1/clients/21").status(404);
        exchange.respond("{\"developerMessage\":\"not found\"}");

        assertThat(exchange.property(PrivacyRequestState.PROCESS_PROPERTY)).isNull();
        verifyNoInteractions(this.accessLog);
    }

    @Test
    void stateRecordsTheUserAndTheirForwardedAddress() throws IOException {
        seesAll(false);

        final PrivacyRequestState state = new Exchange("GET", "v1/clients/21").header("X-Forwarded-For", "10.1.2.3, 172.16.0.1").request()
                .state();

        assertThat(state.userId()).isEqualTo(USER_ID);
        assertThat(state.seesAll()).isFalse();
        assertThat(state.ipAddress()).isEqualTo("10.1.2.3");
        assertThat(state.target().clientId()).isEqualTo(CLIENT_ID);
    }

    @Test
    void aFailedAccessLogDoesNotStopTheView() throws IOException {
        seesAll(false);
        doThrow(new IllegalStateException("log table locked")).when(this.accessLog).record(anyLong(), any(), any(), any(), anyBoolean(),
                any(), any());

        assertThat(new Exchange("GET", "v1/clients/21").respond(CLIENT_BODY)).doesNotContain(MOBILE);
    }

    // ---- reads: bodies that cannot be read

    @Test
    void unreadableBodyThatShouldBeMaskedIsReplacedByTheHiddenError() throws IOException {
        seesAll(false);

        final String sent = new Exchange("GET", "v1/clients/21").respond("{\"mobileNo\": " + MOBILE + " broken");

        assertThat(sent).doesNotContain(MOBILE);
        assertThat(json(sent).get("userMessageGlobalisationCode").getAsString()).isEqualTo("error.msg.privacy.pii.hidden");
    }

    @Test
    void unreadableReportForAUserWithTheRightIsSentAsItIs() throws IOException {
        seesAll(true);
        final String body = "{\"columnHeaders\": broken";

        assertThat(new Exchange("GET", "v1/runreports/ClientListing").respond(body)).isEqualTo(body);
    }

    @Test
    void bodiesThatAreNeitherJsonNorCsvAreNotRead() throws IOException {
        seesAll(false);
        final String body = "%PDF-1.7 0772123456";

        assertThat(new Exchange("GET", "v1/runreports/ClientListing").type(new MediaType("application", "pdf")).respond(body))
                .isEqualTo(body);
    }

    // ---- writes: masked values are refused

    @Test
    void writeThatWouldSaveAMaskedValueIsRefused() throws IOException {
        final Exchange exchange = new Exchange("PUT", "v1/clients/21").sending("{\"firstname\":\"Jane\",\"address\":[{\"street\":\""
                + PiiMasker.maskValue("Plot 12 Kampala Road") + "\"}]," + "\"mobileNo\":\"" + PiiMasker.maskValue(MOBILE) + "\"}")
                .request();

        final ArgumentCaptor<Response> refusal = ArgumentCaptor.forClass(Response.class);
        verify(exchange.request).abortWith(refusal.capture());
        assertThat(refusal.getValue().getStatus()).isEqualTo(400);
        final JsonObject error = json((String) refusal.getValue().getEntity());
        assertThat(error.get("userMessageGlobalisationCode").getAsString()).isEqualTo("error.msg.privacy.masked.value");
        final JsonArray errors = error.getAsJsonArray("errors");
        assertThat(errors).hasSize(2);
        assertThat(errors.get(0).getAsJsonObject().get("parameterName").getAsString()).isEqualTo("street");
        assertThat(errors.get(1).getAsJsonObject().get("parameterName").getAsString()).isEqualTo("mobileNo");
    }

    @Test
    void writeWithFullValuesGoesThroughWithItsBodyIntact() throws IOException {
        final String body = "{\"firstname\":\"Jane\",\"mobileNo\":\"" + MOBILE + "\"}";

        final Exchange exchange = new Exchange("POST", "v1/clients").sending(body).request();

        verify(exchange.request, never()).abortWith(any());
        assertThat(exchange.sentEntity()).isEqualTo(body);
    }

    @Test
    void maskedValueInAClientDatatableWriteIsRefused() throws IOException {
        final Exchange exchange = new Exchange("POST", "v1/datatables/dt_next_of_kin/21").sending("{\"phone\":\"******3456\"}").request();

        verify(exchange.request).abortWith(any());
    }

    @Test
    void maskedValueInAnAddressWriteIsRefused() throws IOException {
        final Exchange exchange = new Exchange("PUT", "v1/client/21/addresses").sending("[\"**ad\"]").request();

        final ArgumentCaptor<Response> refusal = ArgumentCaptor.forClass(Response.class);
        verify(exchange.request).abortWith(refusal.capture());
        assertThat((String) refusal.getValue().getEntity()).contains("`body`");
    }

    @Test
    void malformedJsonIsLeftForFineractToReport() throws IOException {
        final Exchange exchange = new Exchange("POST", "v1/clients").sending("{\"mobileNo\": ****3456").request();

        verify(exchange.request, never()).abortWith(any());
        assertThat(exchange.sentEntity()).isEqualTo("{\"mobileNo\": ****3456");
    }

    @Test
    void writesWithoutPersonalDataAreNotRead() throws IOException {
        final Exchange exchange = new Exchange("POST", "v1/loans").sending("{\"note\":\"****3456\"}").request();

        verify(exchange.request, never()).getEntityStream();
        verify(exchange.request, never()).abortWith(any());
    }

    @Test
    void nonJsonWritesAreNotRead() throws IOException {
        final Exchange exchange = new Exchange("POST", "v1/clients").sending("mobileNo=****3456");
        when(exchange.request.getMediaType()).thenReturn(MediaType.APPLICATION_FORM_URLENCODED_TYPE);
        exchange.request();

        verify(exchange.request, never()).getEntityStream();
    }

    @Test
    void deletesAreNotRead() throws IOException {
        final Exchange exchange = new Exchange("DELETE", "v1/clients/21").request();

        verify(exchange.request, never()).getEntityStream();
        assertThat(exchange.state()).isNull();
    }
}
