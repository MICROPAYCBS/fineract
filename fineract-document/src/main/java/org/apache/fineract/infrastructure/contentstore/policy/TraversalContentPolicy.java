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

import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.contentstore.exception.ContentPolicyException;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.springframework.stereotype.Component;

@Slf4j
@RequiredArgsConstructor
@Component
public class TraversalContentPolicy implements ContentPolicy {

    private static final Pattern PATH_SEPARATOR = Pattern.compile("[/\\\\]");
    private static final Pattern ONLY_DOTS = Pattern.compile("\\.+");

    private final FineractProperties properties;

    @Override
    public void check(ContentPolicyContext ctx) {
        final var path = ctx.getPath();

        // the path is not part of the message, because its control characters would end up in the log
        if (path.chars().anyMatch(Character::isISOControl)) {
            throw new ContentPolicyException("Control characters are not allowed in a content path");
        }

        // check segment by segment, on both separators, so that nothing around a ".." can hide it
        if (PATH_SEPARATOR.splitAsStream(path).map(String::strip).anyMatch(segment -> ONLY_DOTS.matcher(segment).matches())) {
            throw new ContentPolicyException(String.format("Trying to overwrite a sibling file: %s", path));
        }
    }
}
