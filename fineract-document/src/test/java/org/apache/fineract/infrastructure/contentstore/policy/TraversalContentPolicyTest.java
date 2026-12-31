/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.infrastructure.contentstore.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.TestConfiguration;
import org.apache.fineract.infrastructure.contentstore.exception.ContentPolicyException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

@Slf4j
@SpringBootTest
@ContextConfiguration(classes = TestConfiguration.class)
class TraversalContentPolicyTest {

    @Autowired
    private TraversalContentPolicy traversalContentPolicy;

    @Test
    void pathTraversal() {
        var paths = List.of("/tmp/../17/michael.vorburger-crepes.jpg", "../17/michael.vorburger-crepes.jpg",
                "/tmp/..//17//michael.vorburger-crepes.jpg", "/tmp/..//17/michael.vorburger-crepes.jpg",
                "..//17/michael.vorburger-crepes.jpg", "../../../../../../../../../../tmp/michael.vorburger-crepes.jpg",
                "/tmp/../../../../../../../../../../tmp/image-text-wrong-content.jsp",
                "../../../../../../../../../../tmp/image-text-wrong-content.jsp", "/test/../tmp/image-text-wrong-content.jsp");

        paths.forEach(path -> {
            log.info("Checking path: {}", path);

            var exception = assertThrows(ContentPolicyException.class, () -> {
                var ctx = ContentPolicyContext.builder().path(path).mimeType("image/jpeg").build();

                traversalContentPolicy.check(ctx);
            });

            assertThat(exception).isNotNull();

            assertThat(exception.getMessage()).startsWith("Trying to overwrite a sibling file:");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = { "documents/clients/1/a\n/../../../../../etc/cron.d/x.pdf", "documents/clients/1/../../x\n.pdf",
            "documents/clients/1/a\r/../../x.pdf", "documents/clients/1/x\u0000.pdf", "documents/clients/1/a\u0085/../../x.pdf" })
    void controlCharactersAreRefused(String path) {
        var exception = assertThrows(ContentPolicyException.class, () -> check(path));

        assertThat(exception.getMessage()).isEqualTo("Control characters are not allowed in a content path");
    }

    @ParameterizedTest
    @ValueSource(strings = { "documents\\clients\\1\\..\\..\\x.pdf", "documents/clients/1/..", "documents/clients/./x.pdf",
            "documents/clients/1/.. /x.pdf", "documents/clients/1/a\u2028/../../x.pdf" })
    void otherTraversalFormsAreRefused(String path) {
        var exception = assertThrows(ContentPolicyException.class, () -> check(path));

        assertThat(exception.getMessage()).startsWith("Trying to overwrite a sibling file:");
    }

    @ParameterizedTest
    @ValueSource(strings = { "documents/clients/1/PwVhJDLHyxUppiby/report.pdf", "documents\\clients\\1\\PwVhJDLHyxUppiby\\report.pdf",
            "documents/clients/1/annual..report v1.2.pdf", "documents/clients/1/.hidden.pdf", "documents/clients/1/résumé.pdf" })
    void ordinaryPathsAreAllowed(String path) {
        assertDoesNotThrow(() -> check(path));
    }

    private void check(String path) {
        traversalContentPolicy.check(ContentPolicyContext.builder().path(path).mimeType("application/pdf").build());
    }
}
