/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.jobs.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.filters.InvalidJsonRequestFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * The loan filters read the body of a batch before the JAX-RS layer does. A body that is not a list of requests is the
 * caller's mistake, so it has to end in HTTP 400 and not in a server error.
 */
@ExtendWith(MockitoExtension.class)
class InvalidBatchRequestBodyTest {

    @InjectMocks
    private LoanCOBFilterHelperImpl helper;

    private final InvalidJsonRequestFilter underTest = new InvalidJsonRequestFilter();
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final AtomicReference<String> bodyReceivedByApi = new AtomicReference<>();

    @ParameterizedTest
    @ValueSource(strings = { "{\"requestId\":1,\"method\":\"GET\",\"relativeUrl\":\"clients/1\"}", "", "null", "[{", "\"text\"", "[null]",
            "[{}]", "[{\"relativeUrl\":\"clients/1\"}]", "[{\"method\":\"GET\"}]", "[{\"method\":\" \",\"relativeUrl\":\"clients/1\"}]",
            "[{\"method\":\"GET\",\"relativeUrl\":\"clients/1\"},{\"method\":\"GET\"}]",
            "[{\"method\":\"POST\",\"relativeUrl\":\"clients\",\"body\":{\"name\":\"x\"}}]" })
    void bodyThatIsNotAListOfRequestsIsABadRequest(final String body) throws Exception {
        send(body);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).contains(InvalidJsonRequestFilter.MESSAGE_CODE)
                .contains(InvalidJsonRequestFilter.MESSAGE);
        assertThat(bodyReceivedByApi.get()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = { "[]", "[{\"requestId\":1,\"method\":\"GET\",\"relativeUrl\":\"clients/1\"}]",
            "[{\"requestId\":1,\"method\":\"POST\",\"relativeUrl\":\"v1/clients\",\"body\":\"{}\",\"unknown\":1}]" })
    void validBatchReachesTheApiWithItsBodyIntact(final String body) throws Exception {
        send(body);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(bodyReceivedByApi.get()).isEqualTo(body);
    }

    @Test
    void committedResponseIsNotTouched() {
        final InvalidJsonException exception = new InvalidJsonException();
        response.setCommitted(true);

        assertThatThrownBy(() -> underTest.doFilter(new MockHttpServletRequest(), response, (req, res) -> {
            throw exception;
        })).isSameAs(exception);
    }

    @Test
    void otherExceptionsAreRethrownUntouched() {
        final IllegalStateException other = new IllegalStateException("a real server error");

        assertThatThrownBy(() -> underTest.doFilter(new MockHttpServletRequest(), response, (req, res) -> {
            throw other;
        })).isSameAs(other);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    private void send(final String body) throws ServletException, IOException {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/fineract-provider/api/v1/batches");
        request.setPathInfo("/v1/batches");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        final FilterChain api = (req, res) -> bodyReceivedByApi
                .set(new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
        final LoanCOBApiFilter loanFilter = new LoanCOBApiFilter(helper);

        underTest.doFilter(request, response, (req, res) -> loanFilter.doFilter(req, res, api));
    }
}
