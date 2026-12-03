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
package com.micropay.fineract.privacy.mask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.micropay.fineract.privacy.mask.PrivacyTarget.Kind;
import org.junit.jupiter.api.Test;

class PrivacyPathsTest {

    @Test
    void recognisesClientDataPaths() {
        assertEquals(new PrivacyTarget(Kind.CLIENT, PrivacyItem.PROFILE, 12L, null, false), PrivacyPaths.forRead("v1/clients/12"));
        assertEquals(Kind.CLIENT_LIST, PrivacyPaths.forRead("/v1/clients").kind());
        assertEquals(PrivacyItem.IDENTIFIERS, PrivacyPaths.forRead("v1/clients/12/identifiers/3").item());
        assertEquals(PrivacyItem.FAMILY, PrivacyPaths.forRead("v1/clients/12/familymembers").item());
        assertEquals(PrivacyItem.CONTACTS, PrivacyPaths.forRead("v1/clients/12/contacts").item());
        assertEquals(PrivacyItem.COMPLIANCE_PROFILE, PrivacyPaths.forRead("v1/clients/12/complianceprofile").item());
        assertEquals(new PrivacyTarget(Kind.CLIENT, PrivacyItem.ADDRESSES, 12L, null, false),
                PrivacyPaths.forRead("v1/client/12/addresses"));
        assertEquals(new PrivacyTarget(Kind.CLIENT, PrivacyItem.PROFILE, null, null, false),
                PrivacyPaths.forRead("v1/clients/external-id/abc"));
        assertNull(PrivacyPaths.forRead("v1/clients/12/accounts"));
        assertNull(PrivacyPaths.forRead("v1/loans/12"));
    }

    @Test
    void withholdsPhotosAndDocumentFilesButNotTheDocumentList() {
        assertTrue(PrivacyPaths.forRead("v1/clients/12/images").blocked());
        assertFalse(PrivacyPaths.forRead("v1/clients/12/documents").blocked());
        assertTrue(PrivacyPaths.forRead("v1/clients/12/documents/4/attachment").blocked());
        final PrivacyTarget identifierFile = PrivacyPaths.forRead("v1/client_identifiers/9/documents/4/attachment");
        assertEquals("9", identifierFile.subjectId());
        assertTrue(identifierFile.blocked());
    }

    @Test
    void recognisesDatatablesReportsAndWrites() {
        assertEquals(new PrivacyTarget(Kind.DATATABLE, PrivacyItem.DATATABLE, 12L, "dt_extra", false),
                PrivacyPaths.forRead("v1/datatables/dt_extra/12"));
        assertEquals(new PrivacyTarget(Kind.REPORT, PrivacyItem.PII_REPORT, null, "Client Listing", false),
                PrivacyPaths.forRead("v1/runreports/Client Listing"));
        assertTrue(PrivacyPaths.isWriteWithPersonalData("v1/clients/12"));
        assertTrue(PrivacyPaths.isWriteWithPersonalData("v1/clients/12/familymembers/3"));
        assertTrue(PrivacyPaths.isWriteWithPersonalData("v1/client/12/addresses"));
        assertTrue(PrivacyPaths.isWriteWithPersonalData("v1/datatables/dt_extra/12"));
        assertFalse(PrivacyPaths.isWriteWithPersonalData("v1/loans/12"));
    }
}
