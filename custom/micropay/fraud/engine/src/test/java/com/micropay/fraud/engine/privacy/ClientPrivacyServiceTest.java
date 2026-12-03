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
package com.micropay.fraud.engine.privacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ClientPrivacyServiceTest {

    @Test
    void replacesTheCustomersNameInAWatchlistReason() {
        assertEquals("'Erased client 12' matches OFAC entry 123 'Ivan Petrov' as 'I. Petrov', name score 91",
                ClientPrivacyService.withoutSubjectName(
                        "'Ivan O'Petrov' matches OFAC entry 123 'Ivan Petrov' as 'I. Petrov', name score 91",
                        ClientPrivacyService.erasedName(12)));
    }

    @Test
    void leavesOtherTextAlone() {
        assertEquals("Amount above the reporting threshold",
                ClientPrivacyService.withoutSubjectName("Amount above the reporting threshold", "x"));
        assertEquals("'odd", ClientPrivacyService.withoutSubjectName("'odd", "x"));
        assertNull(ClientPrivacyService.withoutSubjectName(null, "x"));
    }
}
