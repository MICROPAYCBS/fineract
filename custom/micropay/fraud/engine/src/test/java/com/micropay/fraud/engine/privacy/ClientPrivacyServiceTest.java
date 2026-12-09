/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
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
